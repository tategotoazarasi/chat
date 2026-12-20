package com.example.chat;

import com.google.gson.JsonObject;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 使用运行时生成的自签名证书，在本地回环地址验证 WSS 握手、心跳和认证失败处理。
 *
 * <p>仅在设置 {@code CHAT_INTEGRATION_TESTS=true} 并提供已初始化数据库的连接参数时运行。</p>
 */
@EnabledIfEnvironmentVariable(named = "CHAT_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "server.address=127.0.0.1")
@Import(ChatApplicationTests.TestConfig.class)
class ChatWssIntegrationTests {
	/**
	 * 信任运行时临时证书的本地测试客户端。
	 */
	private static final OkHttpClient CLIENT = TlsTestSupport.loopbackClient();
	/**
	 * 随机 HTTPS/WSS 端口，服务只监听回环地址。
	 */
	@LocalServerPort int port;

	/**
	 * 配置只在本地测试中使用的临时 TLS 密钥库。
	 *
	 * @param registry 动态属性注册表
	 */
	@DynamicPropertySource
	static void sslProperties(DynamicPropertyRegistry registry) {
		registry.add("server.ssl.enabled", () -> "true");
		registry.add("server.ssl.key-store", () -> TlsTestSupport.keyStorePath().toString());
		registry.add("server.ssl.key-store-password", () -> TlsTestSupport.STORE_PASSWORD);
		registry.add("server.ssl.key-store-type", () -> "PKCS12");
		registry.add("server.ssl.key-alias", () -> TlsTestSupport.KEY_ALIAS);
		registry.add("server.ssl.key-password", () -> TlsTestSupport.STORE_PASSWORD);
	}

	/**
	 * 关闭测试客户端。
	 */
	@AfterAll
	static void tearDown() {
		TlsTestSupport.shutdown(CLIENT);
	}

	/**
	 * 验证 WSS 心跳响应、事件契约以及同一 TLS 端口上的 HTTPS HTTP 响应契约。
	 */
	@Test
	void wssHeartbeatAndHttpsContractOverLoopbackTest() throws Exception {
		String token = "c" + randomId();
		try (LoopbackWebSocketClient client = LoopbackWebSocketClient.connect(
				CLIENT, wssUrl(), "accessToken", token)) {
			assertTrue(client.awaitOpen(10, TimeUnit.SECONDS), "WSS connection did not open");
			assertTrue(client.heartbeat());
			JsonObject pong = client.nextEvent();
			assertEquals("heartbeat", pong.get("event").getAsString());
			assertEquals("pong", pong.get("content").getAsString());
			OpenApiContract.validateWebSocketServerEvent(pong);
			assertTrue(client.isOpen());
			assertNull(client.protocolError());
		}
		Request request = new Request.Builder().url("https://127.0.0.1:" + port + "/talk/list/1")
		                                       .header("accessToken", token).get().build();
		try (Response response = CLIENT.newCall(request).execute()) {
			assertEquals(200, response.code());
			String body = response.body() == null ? "" : response.body().string();
			OpenApiContract.validateHttpResponse("GET", "/talk/list/1", 200, body);
		}
	}

	/**
	 * 验证 WSS 连接在无效令牌和缺失令牌时被服务端关闭。
	 */
	@Test
	void wssAuthenticationFailureOverLoopbackTest() throws Exception {
		try (LoopbackWebSocketClient invalid = LoopbackWebSocketClient.connect(
				CLIENT, wssUrl(), "accessToken", "invalid")) {
			assertTrue(invalid.awaitTerminal(10, TimeUnit.SECONDS), "WSS invalid token connection did not close");
			assertFalse(invalid.isOpen());
		}
		try (LoopbackWebSocketClient missing = LoopbackWebSocketClient.connect(CLIENT, wssUrl())) {
			assertTrue(missing.awaitTerminal(10, TimeUnit.SECONDS), "WSS missing token connection did not close");
			assertFalse(missing.isOpen());
		}
	}

	private String wssUrl() {
		return "wss://127.0.0.1:" + port + "/chat";
	}

	private static String randomId() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
	}
}
