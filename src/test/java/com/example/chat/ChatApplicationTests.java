package com.example.chat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 使用真实 HTTP 服务、WebSocket 连接和 MySQL/兼容数据库验证端到端行为。
 * 仅在独立测试库配置好且设置 {@code CHAT_INTEGRATION_TESTS=true} 时运行。
 */
@EnabledIfEnvironmentVariable(named = "CHAT_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "server.address=127.0.0.1")
class ChatApplicationTests {
	/**
	 * 随机端口，测试只监听回环地址。
	 */
	@LocalServerPort int                  port;
	/**
	 * HTTP 测试客户端。
	 */
	@Autowired       TestRestTemplate     http;
	/**
	 * 用于准备和清理测试数据、核对落库状态的 JDBC 工具。
	 */
	@Autowired       JdbcTemplate         jdbc;
	/**
	 * 聊天记录仓库。
	 */
	@Autowired       ChatRecordRepository records;

	/**
	 * 校验同毫秒消息按主键倒序、会话唯一键幂等以及跨会话游标不泄露数据。
	 */
	@Test
	@org.springframework.transaction.annotation.Transactional
	void historyCursorTest() {
		String     buyer = randomId();
		String     shop  = randomId();
		ChatRecord first = records.save(new ChatRecord(buyer, shop, 10L, "first", 1, false, true));
		ChatRecord last  = records.save(new ChatRecord(buyer, shop, 10L, "last", 1, false, true));
		assertEquals(1, records.addTalkList(buyer, shop));
		assertEquals(0, records.addTalkList(buyer, shop));
		assertEquals(last.getId(), records.getTalkRank(buyer, false, 1).get(0).getId());
		assertEquals(last.getId(), records.getTalkRank(shop, true, 1).get(0).getId());
		assertEquals(1, records.getTalkRecordsById(first.getId(), buyer, shop, 10L).size());
		assertTrue(records.getTalkRecordsById(first.getId(), buyer, randomId(), 10L).isEmpty());
	}

	/**
	 * 校验真实 WebSocket 连接上的心跳响应。
	 */
	@Test
	void pingPongTest() throws Exception {
		try (MockUser user = new MockUser("c" + randomId(), port)) {
			user.heartbeat();
			JsonObject pong = user.next();
			assertEquals("heartbeat", pong.get("event").getAsString());
			assertEquals("pong", pong.get("content").getAsString());
			OpenApiContract.validateWebSocketServerEvent(pong);
		}
	}

	private String randomId() {
		return UUID.randomUUID().toString().substring(0, 16);
	}

	private JsonObject request(String token, String path, String body) {
		HttpHeaders headers = new HttpHeaders();
		headers.set("accessToken", token);
		headers.setContentType(MediaType.APPLICATION_JSON);
		ResponseEntity<String> response = http.exchange(path, body == null ? HttpMethod.GET : HttpMethod.POST,
		                                                new HttpEntity<>(body, headers), String.class);
		assertEquals(HttpStatus.OK, response.getStatusCode(), response.getBody());
		OpenApiContract.validateHttpResponse(body == null ? "GET" : "POST", path, response.getStatusCodeValue(),
		                                     response.getBody());
		return JsonParser.parseString(response.getBody()).getAsJsonObject();
	}

	/**
	 * 校验 HTTP 发送、WebSocket 推送、会话列表、历史查询、删除以及在线投递标记。
	 */
	@Test
	void sendReceiveTest() throws Exception {
		String buyer = randomId();
		String shop  = randomId();
		String token = "c" + buyer;
		try (MockUser receiver = new MockUser("s" + shop, port)) {
			receiver.heartbeat();
			assertEquals("pong", receiver.next().get("content").getAsString());
			request(token, "/talk/message/text",
			        "{\"receiver_id\":\"" + shop + "\",\"talk_type\":1,\"text\":\"hello\"}");
			JsonObject listEvent = receiver.next();
			assertEquals("event_talk_list", listEvent.get("event").getAsString());
			OpenApiContract.validateWebSocketServerEvent(listEvent);
			JsonObject talkEvent = receiver.next();
			assertEquals("event_talk", talkEvent.get("event").getAsString());
			OpenApiContract.validateWebSocketServerEvent(talkEvent);
			JsonObject event = talkEvent.getAsJsonObject("content");
			assertEquals(buyer, event.get("sender_id").getAsString());
			assertEquals(shop, event.get("receiver_id").getAsString());
			assertEquals("hello", event.getAsJsonObject("data").get("content").getAsString());
			assertEquals(1, jdbc.queryForObject(
					"SELECT sent FROM chat_record WHERE buyer_id=? AND shop_id=?", Integer.class, buyer, shop).intValue());
			assertEquals(1, request(token, "/talk/list/10", null).getAsJsonArray("data").size());
			JsonObject page = request(token, "/talk/records/0/" + shop + "/1/10", null).getAsJsonObject("data");
			assertEquals("hello", page.getAsJsonArray("rows").get(0).getAsJsonObject().get("content").getAsString());
			request(token, "/talk/delete", "{\"list_id\":\"" + buyer + shop + "\"}");
			assertEquals(0, request(token, "/talk/list/10", null).getAsJsonArray("data").size());
		} finally {
			jdbc.update("DELETE FROM talk WHERE buyer_id=? AND shop_id=?", buyer, shop);
			jdbc.update("DELETE FROM chat_record WHERE buyer_id=? AND shop_id=?", buyer, shop);
		}
	}

	/**
	 * 仅对测试进程随机端口施压，所有写入使用新的用户对，完成后按复合主键清理。
	 */
	@Test
	@EnabledIfEnvironmentVariable(named = "CHAT_STRESS_TESTS", matches = "true")
	void concurrentHttpTest() throws Exception {
		String                               buyer = randomId();
		String                               shop  = randomId();
		java.util.concurrent.ExecutorService pool  = java.util.concurrent.Executors.newFixedThreadPool(8);
		try {
			java.util.List<java.util.concurrent.Callable<JsonObject>> jobs = new java.util.ArrayList<>();
			for (int i = 0; i < 200; i++) {
				String body = "{\"receiver_id\":\"" + shop + "\",\"talk_type\":1,\"text\":\"load-" + i + "\"}";
				jobs.add(() -> request("c" + buyer, "/talk/message/text", body));
			}
			for (java.util.concurrent.Future<JsonObject> result : pool.invokeAll(jobs, 90,
			                                                                     java.util.concurrent.TimeUnit.SECONDS)) {
				assertEquals(200, result.get().get("code").getAsInt());
			}
			assertEquals(200, jdbc.queryForObject(
					"SELECT COUNT(DISTINCT content) FROM chat_record WHERE buyer_id=? AND shop_id=? AND sent=0",
					Integer.class, buyer, shop).intValue());
			assertEquals(1, request("c" + buyer, "/talk/list/1", null).getAsJsonArray("data").size());
		} finally {
			pool.shutdownNow();
			pool.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS);
			jdbc.update("DELETE FROM talk WHERE buyer_id=? AND shop_id=?", buyer, shop);
			jdbc.update("DELETE FROM chat_record WHERE buyer_id=? AND shop_id=?", buyer, shop);
		}
	}

	@org.springframework.boot.test.context.TestConfiguration
	static class TestConfig {
		@org.springframework.context.annotation.Bean
		@org.springframework.context.annotation.Primary
		UserAuthenticator testAuthenticator() {
			return new TestAuthenticator();
		}
	}
}
