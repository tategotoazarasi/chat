package com.example.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 读取 OpenAPI 文档并在测试中断言 HTTP 响应和 WebSocket 事件符合契约。
 *
 * <p>校验器只支持本项目 OpenAPI 文档使用的 JSON Schema 子集，包括引用、
 * 类型、必填字段、枚举、字符串长度与正则、数值范围和数组元素。</p>
 */
final class OpenApiContract {
	private static final Path                    SPEC_PATH = Paths.get("docs", "openapi.yaml");
	private static final Map<String, Object>     SPEC      = loadSpec();
	private static final Set<String>             METHODS   = new HashSet<>();

	static {
		Collections.addAll(METHODS, "get", "post", "put", "patch", "delete", "head", "options");
	}

	private OpenApiContract() {
	}

	/**
	 * 校验 OpenAPI 文档结构、引用、操作定义和文档内示例。
	 */
	static void validateSpec() {
		assertEquals("3.0.3", SPEC.get("openapi"), "openapi version");
		Map<String, Object> info = asMap(SPEC.get("info"));
		assertNonEmpty(info.get("title"), "info.title");
		assertNonEmpty(info.get("version"), "info.version");
		assertCondition(SPEC.get("servers") instanceof List && !((List<?>) SPEC.get("servers")).isEmpty(),
		                "servers must not be empty");

		Map<String, Object> components = asMap(SPEC.get("components"));
		Map<String, Object> schemes    = asMap(components.get("securitySchemes"));
		Map<String, Object> access     = asMap(schemes.get("accessToken"));
		assertEquals("apiKey", access.get("type"), "accessToken security type");
		assertEquals("header", access.get("in"), "accessToken security location");
		assertEquals("accessToken", access.get("name"), "accessToken header name");

		validateAllRefs(SPEC, "$");
		validatePaths();
		validateComponentExamples();
		validateWebSocketExtension();
	}

	/**
	 * 校验实际 HTTP 响应状态码和 JSON 响应体符合 OpenAPI 契约。
	 *
	 * @param method HTTP 方法
	 * @param path   实际请求路径，可以包含参数值
	 * @param status 实际状态码
	 * @param body   实际响应体
	 */
	static void validateHttpResponse(String method, String path, int status, String body) {
		Map<String, Object> operation = operation(method, path);
		Map<String, Object> responses = asMap(operation.get("responses"));
		Object              response  = responses.get(String.valueOf(status));
		if (response == null) {
			throw new AssertionError("HTTP " + status + " is not documented for " + method + " " + path);
		}
		Map<String, Object> resolvedResponse = asMap(resolve(response));
		Map<String, Object> content          = asMap(resolvedResponse.get("content"));
		Map<String, Object> media            = content == null ? null : asMap(content.get("application/json"));
		if (media == null || media.get("schema") == null) {
			throw new AssertionError("No application/json response schema for " + method + " " + path +
			                         " status " + status);
		}
		Object parsed = parseJson(body);
		validateValue(parsed, media.get("schema"), method + " " + path + " -> " + status);
	}

	/**
	 * 校验服务端推送的 WebSocket JSON 事件符合 x-websocket 扩展引用的 schema。
	 *
	 * @param event 实际收到的事件对象
	 */
	static void validateWebSocketServerEvent(JsonObject event) {
		JsonElement eventElement = event.get("event");
		if (eventElement == null || !eventElement.isJsonPrimitive() || !eventElement.getAsJsonPrimitive().isString()) {
			throw new AssertionError("WebSocket event has no string event field");
		}
		String eventName = eventElement.getAsString();
		Map<String, Object> websocket = asMap(SPEC.get("x-websocket"));
		List<Object> messages = (List<Object>) websocket.get("serverMessages");
		for (Object entry : messages) {
			Map<String, Object> message = asMap(entry);
			if (!eventName.equals(message.get("event"))) {
				continue;
			}
			Map<String, Object> payload = asMap(message.get("payload"));
			Object ref = payload.get("$ref");
			if (!(ref instanceof String)) {
				throw new AssertionError("WebSocket event payload must use a $ref: " + eventName);
			}
			validateValue(toJava(event), ref, "x-websocket." + eventName);
			return;
		}
		throw new AssertionError("Undocumented WebSocket server event: " + eventName);
	}

	private static Map<String, Object> loadSpec() {
		if (!Files.isRegularFile(SPEC_PATH)) {
			throw new IllegalStateException("OpenAPI file not found: " + SPEC_PATH.toAbsolutePath());
		}
		try (Reader reader = Files.newBufferedReader(SPEC_PATH, StandardCharsets.UTF_8)) {
			Object root = new Yaml().load(reader);
			if (!(root instanceof Map)) {
				throw new IllegalStateException("OpenAPI file does not contain a mapping: " + SPEC_PATH);
			}
			return asMap(root);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read OpenAPI file: " + SPEC_PATH, e);
		}
	}

	private static void validatePaths() {
		Map<String, Object> paths = asMap(SPEC.get("paths"));
		Set<String>         ids   = new HashSet<>();
		for (Map.Entry<String, Object> pathEntry : paths.entrySet()) {
			String              path       = pathEntry.getKey();
			Map<String, Object> pathItem   = asMap(pathEntry.getValue());
			Set<String>         pathParams = pathParameters(path);
			for (Map.Entry<String, Object> methodEntry : pathItem.entrySet()) {
				String method = methodEntry.getKey().toLowerCase();
				if (!METHODS.contains(method)) {
					continue;
				}
				Map<String, Object> operation = asMap(methodEntry.getValue());
				Object operationId = operation.get("operationId");
				assertNonEmpty(operationId, path + " " + method + " operationId");
				assertCondition(ids.add((String) operationId), "duplicate operationId: " + operationId);
				assertCondition(operation.get("responses") instanceof Map, path + " " + method + " responses");
				Set<String> declared = new HashSet<>();
				for (Object parameter : list(operation.get("parameters"))) {
					Map<String, Object> resolved = asMap(resolve(parameter));
					if ("path".equals(resolved.get("in"))) {
						assertEquals(Boolean.TRUE, resolved.get("required"), path + " parameter required");
						declared.add((String) resolved.get("name"));
					}
				}
				assertEquals(pathParams, declared, path + " " + method + " path parameters");
				validateRequestBodyExamples(operation, path + " " + method + " requestBody");
				validateResponseExamples(operation, path + " " + method);
			}
		}
	}

	private static void validateRequestBodyExamples(Map<String, Object> operation, String location) {
		Object requestBodyValue = operation.get("requestBody");
		if (requestBodyValue == null) {
			return;
		}
		Map<String, Object> requestBody = asMap(resolve(requestBodyValue));
		Map<String, Object> content     = asMap(requestBody.get("content"));
		if (content == null) {
			return;
		}
		for (Map.Entry<String, Object> mediaEntry : content.entrySet()) {
			Map<String, Object> media = asMap(mediaEntry.getValue());
			Object schema = media.get("schema");
			if (schema == null) {
				continue;
			}
			Map<String, Object> examples = media.get("examples") instanceof Map
			                               ? asMap(media.get("examples")) : Collections.emptyMap();
			for (Map.Entry<String, Object> exampleEntry : examples.entrySet()) {
				Object example = exampleEntry.getValue();
				Object value = example instanceof Map && ((Map<?, ?>) example).containsKey("value")
				               ? ((Map<?, ?>) example).get("value") : example;
				validateValue(value, schema, location + "." + mediaEntry.getKey() + "." + exampleEntry.getKey());
			}
		}
	}

	private static void validateResponseExamples(Map<String, Object> operation, String location) {
		Map<String, Object> responses = asMap(operation.get("responses"));
		for (Map.Entry<String, Object> responseEntry : responses.entrySet()) {
			Map<String, Object> response = asMap(resolve(responseEntry.getValue()));
			Object contentValue = response.get("content");
			if (!(contentValue instanceof Map)) {
				continue;
			}
			Map<String, Object> content = asMap(contentValue);
			for (Map.Entry<String, Object> mediaEntry : content.entrySet()) {
				Map<String, Object> media = asMap(mediaEntry.getValue());
				if (media.get("schema") != null) {
					validateSchemaExamples(media.get("schema"),
					                       location + ".response." + responseEntry.getKey() + "." +
					                       mediaEntry.getKey());
				}
				Object examplesValue = media.get("examples");
				if (!(examplesValue instanceof Map)) {
					continue;
				}
				for (Map.Entry<String, Object> exampleEntry : asMap(examplesValue).entrySet()) {
					Object example = exampleEntry.getValue();
					Object value = example instanceof Map && ((Map<?, ?>) example).containsKey("value")
					               ? ((Map<?, ?>) example).get("value") : example;
					validateValue(value, media.get("schema"),
					              location + ".response." + responseEntry.getKey() + "." + exampleEntry.getKey());
				}
			}
		}
	}

	private static void validateComponentExamples() {
		Map<String, Object> schemas = asMap(asMap(SPEC.get("components")).get("schemas"));
		for (Map.Entry<String, Object> entry : schemas.entrySet()) {
			validateSchemaExamples(entry.getValue(), "components.schemas." + entry.getKey());
		}
	}

	/**
	 * 递归校验 schema 中的 example 字段与字段本身声明的约束一致。
	 *
	 * @param schemaValue schema 节点
	 * @param location    错误定位路径
	 */
	private static void validateSchemaExamples(Object schemaValue, String location) {
		Map<String, Object> schema = asMap(resolve(schemaValue));
		if (schema.containsKey("example")) {
			validateValue(schema.get("example"), schemaValue, location);
		}
		Object propertiesValue = schema.get("properties");
		if (propertiesValue instanceof Map) {
			for (Map.Entry<String, Object> property : asMap(propertiesValue).entrySet()) {
				Object propertySchema = property.getValue();
				Map<String, Object> resolved = asMap(resolve(propertySchema));
				if (resolved.containsKey("example")) {
					validateValue(resolved.get("example"), propertySchema, location + "." + property.getKey());
				}
			}
		}
	}

	private static void validateWebSocketExtension() {
		Map<String, Object> websocket = asMap(SPEC.get("x-websocket"));
		assertNonEmpty(websocket.get("url"), "x-websocket.url");
		Map<String, Object> handshake = asMap(websocket.get("handshake"));
		assertEquals("accessToken", handshake.get("header"), "x-websocket handshake header");
		List<Object> messages = (List<Object>) websocket.get("serverMessages");
		assertCondition(messages != null && !messages.isEmpty(), "x-websocket serverMessages");
		for (Object item : messages) {
			Map<String, Object> message = asMap(item);
			Object event = message.get("event");
			assertNonEmpty(event, "x-websocket event name");
			Map<String, Object> payload = asMap(message.get("payload"));
			Object ref = payload.get("$ref");
			assertCondition(ref instanceof String, "x-websocket payload ref for " + event);
			Map<String, Object> schema = asMap(resolve(ref));
			Map<String, Object> props = asMap(schema.get("properties"));
			Map<String, Object> eventSchema = asMap(props.get("event"));
			assertCondition(list(eventSchema.get("enum")).contains(event),
			                "x-websocket event schema does not allow " + event);
		}
	}

	private static void validateAllRefs(Object node, String location) {
		if (node instanceof Map) {
			for (Map.Entry<?, ?> entry : ((Map<?, ?>) node).entrySet()) {
				if ("$ref".equals(entry.getKey())) {
					Object ref = entry.getValue();
					assertCondition(ref instanceof String && ((String) ref).startsWith("#/"),
					                "local $ref required at " + location);
					resolve(ref);
				} else {
					validateAllRefs(entry.getValue(), location + "/" + entry.getKey());
				}
			}
		} else if (node instanceof List) {
			List<?> list = (List<?>) node;
			for (int i = 0; i < list.size(); i++) {
				validateAllRefs(list.get(i), location + "/" + i);
			}
		}
	}

	private static Map<String, Object> operation(String method, String concretePath) {
		Map<String, Object> paths = asMap(SPEC.get("paths"));
		for (Map.Entry<String, Object> entry : paths.entrySet()) {
			if (!pathMatches(entry.getKey(), concretePath)) {
				continue;
			}
			Map<String, Object> pathItem = asMap(entry.getValue());
			Object op = pathItem.get(method.toLowerCase());
			if (op != null) {
				return asMap(op);
			}
		}
		throw new AssertionError("No OpenAPI operation for " + method + " " + concretePath);
	}

	private static boolean pathMatches(String template, String concretePath) {
		String[] expected = template.split("/", -1);
		String[] actual   = concretePath.split("/", -1);
		if (expected.length != actual.length) {
			return false;
		}
		for (int i = 0; i < expected.length; i++) {
			if (expected[i].startsWith("{") && expected[i].endsWith("}")) {
				if (actual[i].isEmpty()) {
					return false;
				}
			} else if (!expected[i].equals(actual[i])) {
				return false;
			}
		}
		return true;
	}

	private static Set<String> pathParameters(String path) {
		Set<String> names = new HashSet<>();
		int start = 0;
		while (true) {
			int open = path.indexOf('{', start);
			if (open < 0) {
				return names;
			}
			int close = path.indexOf('}', open);
			if (close < 0) {
				throw new AssertionError("Invalid path template: " + path);
			}
			names.add(path.substring(open + 1, close));
			start = close + 1;
		}
	}

	private static void validateValue(Object value, Object schemaValue, String path) {
		Map<String, Object> schema = asMap(resolve(schemaValue));
		Object type = schema.get("type");
		if (type != null) {
			validateType(value, (String) type, schema, path);
		}
		if (value == null) {
			return;
		}
		Object enumValue = schema.get("enum");
		if (enumValue instanceof List && !containsValue((List<?>) enumValue, value)) {
			throw new AssertionError(path + ": value " + value + " is not in enum " + enumValue);
		}
		Object pattern = schema.get("pattern");
		if (pattern instanceof String && value instanceof String &&
		    !Pattern.compile((String) pattern).matcher((String) value).matches()) {
			throw new AssertionError(path + ": string does not match pattern " + pattern + ": " + value);
		}
		if (value instanceof String) {
			String text = (String) value;
			int length = text.codePointCount(0, text.length());
			if (schema.get("minLength") instanceof Number &&
			    length < ((Number) schema.get("minLength")).intValue()) {
				throw new AssertionError(path + ": string is shorter than minLength");
			}
			if (schema.get("maxLength") instanceof Number &&
			    length > ((Number) schema.get("maxLength")).intValue()) {
				throw new AssertionError(path + ": string is longer than maxLength");
			}
		}
		if (value instanceof Number) {
			BigDecimal number = decimal((Number) value);
			if (schema.get("minimum") instanceof Number &&
			    number.compareTo(decimal((Number) schema.get("minimum"))) < 0) {
				throw new AssertionError(path + ": number is smaller than minimum");
			}
			if (schema.get("maximum") instanceof Number &&
			    number.compareTo(decimal((Number) schema.get("maximum"))) > 0) {
				throw new AssertionError(path + ": number is greater than maximum");
			}
		}
		if (value instanceof Map) {
			validateObject(asMap(value), schema, path);
		} else if (value instanceof List) {
			Object itemsSchema = schema.get("items");
			if (itemsSchema != null) {
				List<?> items = (List<?>) value;
				for (int i = 0; i < items.size(); i++) {
					validateValue(items.get(i), itemsSchema, path + "[" + i + "]");
				}
			}
		}
	}

	private static void validateType(Object value, String type, Map<String, Object> schema, String path) {
		boolean valid;
		switch (type) {
			case "object":
				valid = value instanceof Map;
				break;
			case "array":
				valid = value instanceof List;
				break;
			case "string":
				valid = value instanceof String;
				break;
			case "integer":
				valid = value instanceof Number && isInteger((Number) value);
				break;
			case "number":
				valid = value instanceof Number;
				break;
			case "boolean":
				valid = value instanceof Boolean;
				break;
			default:
				throw new AssertionError("Unsupported schema type at " + path + ": " + type);
		}
		if (!valid) {
			throw new AssertionError(path + ": expected " + type + " but was " +
			                         (value == null ? "null" : value.getClass().getSimpleName()));
		}
		if (value instanceof Number && "integer".equals(type)) {
			BigDecimal number = decimal((Number) value);
			Object format = schema.get("format");
			if ("int32".equals(format) &&
			    (number.compareTo(BigDecimal.valueOf(Integer.MIN_VALUE)) < 0 ||
			     number.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0)) {
				throw new AssertionError(path + ": int32 out of range: " + number);
			}
			if ("int64".equals(format) &&
			    (number.compareTo(BigDecimal.valueOf(Long.MIN_VALUE)) < 0 ||
			     number.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0)) {
				throw new AssertionError(path + ": int64 out of range: " + number);
			}
		}
	}

	private static void validateObject(Map<String, Object> object, Map<String, Object> schema, String path) {
		Object requiredValue = schema.get("required");
		if (requiredValue instanceof List) {
			for (Object required : (List<?>) requiredValue) {
				if (!object.containsKey(required)) {
					throw new AssertionError(path + ": missing required field " + required);
				}
			}
		}
		Object propertiesValue = schema.get("properties");
		if (!(propertiesValue instanceof Map)) {
			return;
		}
		Map<String, Object> properties = asMap(propertiesValue);
		for (Map.Entry<String, Object> entry : object.entrySet()) {
			Object propertySchema = properties.get(entry.getKey());
			if (propertySchema != null) {
				validateValue(entry.getValue(), propertySchema, path + "." + entry.getKey());
			}
		}
	}

	private static boolean containsValue(List<?> values, Object actual) {
		for (Object expected : values) {
			if (numericOrObjectEquals(expected, actual)) {
				return true;
			}
		}
		return false;
	}

	private static boolean numericOrObjectEquals(Object expected, Object actual) {
		if (expected instanceof Number && actual instanceof Number) {
			return decimal((Number) expected).compareTo(decimal((Number) actual)) == 0;
		}
		return Objects.equals(expected, actual);
	}

	private static boolean isInteger(Number value) {
		return decimal(value).stripTrailingZeros().scale() <= 0;
	}

	private static BigDecimal decimal(Number value) {
		if (value instanceof BigDecimal) {
			return (BigDecimal) value;
		}
		return new BigDecimal(value.toString());
	}

	private static Object parseJson(String body) {
		if (body == null || body.trim().isEmpty()) {
			throw new AssertionError("Expected JSON response body");
		}
		try {
			return toJava(JsonParser.parseString(body));
		} catch (RuntimeException e) {
			throw new AssertionError("Response body is not valid JSON: " + body, e);
		}
	}

	private static Object toJava(JsonElement element) {
		if (element == null || element.isJsonNull()) {
			return null;
		}
		if (element.isJsonObject()) {
			Map<String, Object> map = new LinkedHashMap<>();
			JsonObject object = element.getAsJsonObject();
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				map.put(entry.getKey(), toJava(entry.getValue()));
			}
			return map;
		}
		if (element.isJsonArray()) {
			List<Object> list = new ArrayList<>();
			JsonArray array = element.getAsJsonArray();
			for (JsonElement item : array) {
				list.add(toJava(item));
			}
			return list;
		}
		JsonPrimitive primitive = element.getAsJsonPrimitive();
		if (primitive.isBoolean()) {
			return primitive.getAsBoolean();
		}
		if (primitive.isNumber()) {
			return new BigDecimal(primitive.getAsString());
		}
		return primitive.getAsString();
	}

	private static Object resolve(Object refOrValue) {
		if (refOrValue instanceof String) {
			return resolveReference((String) refOrValue);
		}
		if (!(refOrValue instanceof Map)) {
			return refOrValue;
		}
		Map<String, Object> map = asMap(refOrValue);
		Object refValue = map.get("$ref");
		if (!(refValue instanceof String)) {
			return map;
		}
		return resolveReference((String) refValue);
	}

	private static Object resolveReference(String ref) {
		if (!ref.startsWith("#/")) {
			throw new AssertionError("Only local $ref values are supported: " + ref);
		}
		Object current = SPEC;
		for (String rawSegment : ref.substring(2).split("/")) {
			String segment = rawSegment.replace("~1", "/").replace("~0", "~");
			if (current instanceof Map) {
				current = ((Map<?, ?>) current).get(segment);
			} else if (current instanceof List) {
				current = ((List<?>) current).get(Integer.parseInt(segment));
			} else {
				throw new AssertionError("Cannot resolve $ref: " + ref);
			}
			if (current == null) {
				throw new AssertionError("Unresolved $ref: " + ref);
			}
		}
		return current;
	}

	private static Map<String, Object> asMap(Object value) {
		if (value == null) {
			return null;
		}
		if (!(value instanceof Map)) {
			throw new AssertionError("Expected mapping but was " + value.getClass().getSimpleName());
		}
		return (Map<String, Object>) value;
	}

	private static List<?> list(Object value) {
		return value instanceof List ? (List<?>) value : Collections.emptyList();
	}

	private static void assertNonEmpty(Object value, String location) {
		assertCondition(value instanceof String && !((String) value).isEmpty(), location + " must not be empty");
	}

	private static void assertEquals(Object expected, Object actual, String message) {
		if (!Objects.equals(expected, actual)) {
			throw new AssertionError(message + ": expected " + expected + " but was " + actual);
		}
	}

	private static void assertCondition(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
