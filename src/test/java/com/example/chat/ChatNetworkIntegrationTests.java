package com.example.chat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 仅在本地回环真实网络上验证图片 HTTPS 上传、WebSocket 认证失败、畸形帧和重连替换。
 *
 * <p>需要设置 {@code CHAT_INTEGRATION_TESTS=true} 并提供已初始化数据库的连接参数。</p>
 */
@EnabledIfEnvironmentVariable(named = "CHAT_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "server.address=127.0.0.1")
@Import(ChatApplicationTests.TestConfig.class)
class ChatNetworkIntegrationTests {
	/**
	 * 测试用 OkHttp 客户端，连接 127.0.0.1 并信任运行时生成的临时证书。
	 */
	private static final OkHttpClient       CLIENT = TlsTestSupport.loopbackClient();
	/**
	 * 本地回环 HTTPS 上传服务，按需启动。
	 */
	private static volatile LoopbackUploadServer uploadServer;
	/**
	 * 随机端口，服务只监听回环地址。
	 */
	@LocalServerPort int           port;
	/**
	 * 用于核对落库状态和清理测试数据的 JDBC 工具。
	 */
	@Autowired       JdbcTemplate  jdbc;

	/**
	 * 将上传服务地址注入 Spring 配置，使真实 {@link ImageUploader} 通过 HTTPS 调用本地回环服务。
	 *
	 * @param registry 动态属性注册表
	 */
	@DynamicPropertySource
	static void uploadProperties(DynamicPropertyRegistry registry) {
		registry.add("chat.upload-url", () -> uploadServer().url());
	}

	private static synchronized LoopbackUploadServer uploadServer() {
		if (uploadServer == null) {
			uploadServer = LoopbackUploadServer.start();
		}
		return uploadServer;
	}

	/**
	 * 关闭测试客户端和上传服务。
	 */
	@AfterAll
	static void tearDown() {
		TlsTestSupport.shutdown(CLIENT);
		if (uploadServer != null) {
			uploadServer.close();
		}
	}

	/**
	 * 通过真实 HTTP multipart 上传图片，验证本地 HTTPS 上传服务、响应契约、WebSocket 推送和落库内容。
	 */
	@Test
	void imageUploadOverLoopbackHttpsTest() throws Exception {
		String buyer      = randomId();
		String shop       = randomId();
		String buyerToken = "c" + buyer;
		String shopToken  = "s" + shop;
		byte[] image      = new byte[]{1, 2, 3, 4, 5};
		LoopbackUploadServer upload = uploadServer();
		upload.reset();
		try (LoopbackWebSocketClient receiver = LoopbackWebSocketClient.connect(
				CLIENT, webSocketUrl(), "accessToken", shopToken)) {
			assertTrue(receiver.awaitOpen(5, TimeUnit.SECONDS), "receiver WebSocket did not open");
			MultipartBody body = new MultipartBody.Builder().setType(MultipartBody.FORM)
			                                                .addFormDataPart("talk_type", "1")
			                                                .addFormDataPart("receiver_id", shop)
			                                                .addFormDataPart("image", "image.png",
			                                                                 RequestBody.create(image,
			                                                                                    MediaType.get("image/png")))
			                                                .build();
			HttpResult response = http("POST", "/talk/message/image", buyerToken, body);
			assertContract(response, "POST", "/talk/message/image", 200);
			assertEquals(1, upload.requestCount());
			assertEquals(buyerToken, upload.lastToken());
			assertEquals(Integer.valueOf(0), upload.lastFileType());
			assertArrayEquals(image, upload.lastImage());
			assertFalse(upload.failed());

			JsonObject listEvent = receiver.nextEvent();
			assertEquals("event_talk_list", listEvent.get("event").getAsString());
			OpenApiContract.validateWebSocketServerEvent(listEvent);
			JsonObject talkEvent = receiver.nextEvent();
			assertEquals("event_talk", talkEvent.get("event").getAsString());
			OpenApiContract.validateWebSocketServerEvent(talkEvent);
			JsonObject talkContent = talkEvent.getAsJsonObject("content");
			assertEquals(buyer, talkContent.get("sender_id").getAsString());
			assertEquals(shop, talkContent.get("receiver_id").getAsString());
			JsonObject data = talkContent.getAsJsonObject("data");
			assertEquals(2, data.get("msg_type").getAsInt());
			assertEquals("/images/uploaded.png", data.getAsJsonObject("file").get("url").getAsString());

			HttpResult records = http("GET", "/talk/records/0/" + shop + "/1/10", buyerToken, null);
			assertContract(records, "GET", "/talk/records/0/" + shop + "/1/10", 200);
			JsonObject page = JsonParser.parseString(records.body).getAsJsonObject().getAsJsonObject("data");
			JsonObject row = page.getAsJsonArray("rows").get(0).getAsJsonObject();
			assertEquals(2, row.get("msg_type").getAsInt());
			assertEquals("/images/uploaded.png", row.getAsJsonObject("file").get("url").getAsString());
			assertEquals("/images/uploaded.png", jdbc.queryForObject(
					"SELECT content FROM chat_record WHERE buyer_id=? AND shop_id=?", String.class, buyer, shop));
			assertNull(receiver.protocolError());
		} finally {
			cleanup(buyer, shop);
		}
	}

	/**
	 * 在真实 WebSocket 连接上验证无效令牌、缺失令牌和重复令牌都会被服务端关闭。
	 */
	@Test
	void webSocketAuthenticationFailureOverLoopbackTest() throws Exception {
		String validToken1 = "c" + randomId();
		String validToken2 = "s" + randomId();
		try (LoopbackWebSocketClient invalid = LoopbackWebSocketClient.connect(
				CLIENT, webSocketUrl(), "accessToken", "invalid")) {
			assertTrue(invalid.awaitTerminal(5, TimeUnit.SECONDS), "invalid token connection did not close");
			assertFalse(invalid.isOpen());
		}
		try (LoopbackWebSocketClient missing = LoopbackWebSocketClient.connect(CLIENT, webSocketUrl())) {
			assertTrue(missing.awaitTerminal(5, TimeUnit.SECONDS), "missing token connection did not close");
			assertFalse(missing.isOpen());
		}
		try (LoopbackWebSocketClient duplicate = LoopbackWebSocketClient.connect(
				CLIENT, webSocketUrl(), "accessToken", validToken1, "accessToken", validToken2)) {
			assertTrue(duplicate.awaitTerminal(5, TimeUnit.SECONDS), "duplicate token connection did not close");
			assertFalse(duplicate.isOpen());
		}
		try (LoopbackWebSocketClient valid = LoopbackWebSocketClient.connect(
				CLIENT, webSocketUrl(), "accessToken", validToken1)) {
			assertTrue(valid.awaitOpen(5, TimeUnit.SECONDS), "valid connection did not open");
			assertTrue(valid.heartbeat());
			JsonObject pong = valid.nextEvent();
			assertEquals("heartbeat", pong.get("event").getAsString());
			assertEquals("pong", pong.get("content").getAsString());
			OpenApiContract.validateWebSocketServerEvent(pong);
		}
	}

	/**
	 * 在真实 WebSocket 连接上发送多种畸形帧，确认连接保持打开且后续心跳仍有响应。
	 */
	@Test
	void malformedFramesOverLoopbackTest() throws Exception {
		String token = "c" + randomId();
		try (LoopbackWebSocketClient client = LoopbackWebSocketClient.connect(
				CLIENT, webSocketUrl(), "accessToken", token)) {
			assertTrue(client.awaitOpen(5, TimeUnit.SECONDS), "WebSocket did not open");
			String[] frames = new String[]{"", "{", "not-json", "[]", "null", "\"text\"", "{}",
					"{\"event\":[]}", "{\"event\":null}", "{\"event\":\"unknown\"}",
					"{\"content\":\"pong\"}"};
			for (String frame : frames) {
				assertTrue(client.send(frame), "failed to send frame: " + frame);
			}
			assertNull(client.poll(300, TimeUnit.MILLISECONDS));
			assertTrue(client.isOpen());
			assertTrue(client.heartbeat());
			JsonObject pong = client.nextEvent();
			assertEquals("heartbeat", pong.get("event").getAsString());
			assertEquals("pong", pong.get("content").getAsString());
			OpenApiContract.validateWebSocketServerEvent(pong);
			assertTrue(client.isOpen());
			assertNull(client.protocolError());
		}
	}

	/**
	 * 验证同一账号建立新连接时旧连接被关闭，新连接继续收到心跳和 HTTP 触发的消息推送。
	 */
	@Test
	void webSocketReconnectReplacesOldConnectionTest() throws Exception {
		String buyer      = randomId();
		String shop       = randomId();
		String buyerToken = "c" + buyer;
		String shopToken  = "s" + shop;
		LoopbackWebSocketClient first = LoopbackWebSocketClient.connect(
				CLIENT, webSocketUrl(), "accessToken", shopToken);
		try {
			assertTrue(first.awaitOpen(5, TimeUnit.SECONDS), "first connection did not open");
			assertTrue(first.heartbeat());
			JsonObject firstPong = first.nextEvent();
			assertEquals("heartbeat", firstPong.get("event").getAsString());
			OpenApiContract.validateWebSocketServerEvent(firstPong);

			try (LoopbackWebSocketClient second = LoopbackWebSocketClient.connect(
					CLIENT, webSocketUrl(), "accessToken", shopToken)) {
				assertTrue(second.awaitOpen(5, TimeUnit.SECONDS), "second connection did not open");
				assertTrue(first.awaitTerminal(5, TimeUnit.SECONDS), "old connection was not closed");
				assertFalse(first.isOpen());
				assertTrue(second.heartbeat());
				JsonObject secondPong = second.nextEvent();
				assertEquals("heartbeat", secondPong.get("event").getAsString());
				OpenApiContract.validateWebSocketServerEvent(secondPong);

				JsonObject message = new JsonObject();
				message.addProperty("receiver_id", shop);
				message.addProperty("talk_type", 1);
				message.addProperty("text", "reconnect");
				HttpResult send = http("POST", "/talk/message/text", buyerToken,
						jsonBody(message.toString()));
				assertContract(send, "POST", "/talk/message/text", 200);

				JsonObject listEvent = second.nextEvent();
				assertEquals("event_talk_list", listEvent.get("event").getAsString());
				OpenApiContract.validateWebSocketServerEvent(listEvent);
				JsonObject talkEvent = second.nextEvent();
				assertEquals("event_talk", talkEvent.get("event").getAsString());
				OpenApiContract.validateWebSocketServerEvent(talkEvent);
				JsonObject content = talkEvent.getAsJsonObject("content");
				assertEquals(buyer, content.get("sender_id").getAsString());
				assertEquals(shop, content.get("receiver_id").getAsString());
				assertEquals("reconnect",
				             content.getAsJsonObject("data").get("content").getAsString());
				assertNull(first.poll(200, TimeUnit.MILLISECONDS));
				assertEquals(1, jdbc.queryForObject(
						"SELECT sent FROM chat_record WHERE buyer_id=? AND shop_id=?",
						Integer.class, buyer, shop).intValue());
				HttpResult list = http("GET", "/talk/list/10", buyerToken, null);
				assertContract(list, "GET", "/talk/list/10", 200);
				assertEquals(1, JsonParser.parseString(list.body).getAsJsonObject()
				                             .getAsJsonArray("data").size());
				assertNull(second.protocolError());
			}
		} finally {
			first.close();
			cleanup(buyer, shop);
		}
	}

	private String webSocketUrl() {
		return "ws://127.0.0.1:" + port + "/chat";
	}

	private static String randomId() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
	}

	private static RequestBody jsonBody(String json) {
		return RequestBody.create(json, MediaType.get("application/json; charset=utf-8"));
	}

	private HttpResult http(String method, String path, String token, RequestBody body) throws IOException {
		Request.Builder builder = new Request.Builder().url("http://127.0.0.1:" + port + path);
		if (token != null) {
			builder.header("accessToken", token);
		}
		if (body == null) {
			builder.method(method, null);
		} else {
			builder.method(method, body);
		}
		try (Response response = CLIENT.newCall(builder.build()).execute()) {
			String text = response.body() == null ? "" : response.body().string();
			return new HttpResult(response.code(), text, response.header("Content-Type"));
		}
	}

	private static void assertContract(HttpResult result, String method, String path, int status) {
		assertEquals(status, result.status, result.body);
		assertNotNull(result.contentType);
		assertTrue(result.contentType.startsWith("application/json"),
		           "Content-Type: " + result.contentType);
		OpenApiContract.validateHttpResponse(method, path, result.status, result.body);
	}

	private void cleanup(String buyer, String shop) {
		jdbc.update("DELETE FROM talk WHERE buyer_id=? AND shop_id=?", buyer, shop);
		jdbc.update("DELETE FROM chat_record WHERE buyer_id=? AND shop_id=?", buyer, shop);
	}

	/**
	 * 注入信任临时回环证书的真实上传器；认证器由共享测试配置提供。
	 */
	@TestConfiguration
	static class TestConfig {
		@Bean
		@Primary
		ImageUploader networkTestImageUploader(@Value("${chat.upload-url}") String url) {
			return new ImageUploader(url, CLIENT);
		}
	}

	private static final class HttpResult {
		private final int    status;
		private final String body;
		private final String contentType;

		private HttpResult(int status, String body, String contentType) {
			this.status      = status;
			this.body        = body;
			this.contentType = contentType;
		}
	}
}
