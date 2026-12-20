package com.example.chat;

import com.example.chat.config.WebSocketConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.GsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.socket.server.standard.ServerEndpointRegistration;

import javax.websocket.RemoteEndpoint;
import javax.websocket.Session;
import javax.websocket.server.HandshakeRequest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 在进程内贯通握手、身份校验、HTTP 消息发送、WebSocket 事件和投递标记。
 * 模拟数据库及网络边界，使用真实的端点创建流程和序列化代码。
 */
class ChatDeliveryTests {
	private final ServerEndpointRegistration registration = new WebSocketConfig().chatEndpoint();

	@Test
	void configBeansTest() {
		WebSocketConfig config = new WebSocketConfig();
		assertNotNull(config.userAuthenticator());
		assertNotNull(config.serverEndpointExporter());
	}

	@Test
	void missingOrDuplicateTokenTest() {
		HandshakeRequest request = mock(HandshakeRequest.class);
		registration.getUserProperties().put("accessToken", "stale");
		when(request.getHeaders()).thenReturn(Collections.singletonMap("Origin", Collections.singletonList("test")));
		registration.modifyHandshake(registration, request, null);
		assertFalse(registration.getUserProperties().containsKey("accessToken"));
		when(request.getHeaders()).thenReturn(Collections.singletonMap("accessToken", Arrays.asList("a", "b")));
		registration.modifyHandshake(registration, request, null);
		assertFalse(registration.getUserProperties().containsKey("accessToken"));

		Map<String, List<String>> mixedCase = new LinkedHashMap<>();
		mixedCase.put("accessToken", Collections.singletonList("a"));
		mixedCase.put("Accesstoken", Collections.singletonList("b"));
		when(request.getHeaders()).thenReturn(mixedCase);
		registration.modifyHandshake(registration, request, null);
		assertFalse(registration.getUserProperties().containsKey("accessToken"));

		when(request.getHeaders()).thenReturn(Collections.singletonMap("accessToken", null));
		registration.modifyHandshake(registration, request, null);
		assertFalse(registration.getUserProperties().containsKey("accessToken"));

		when(request.getHeaders()).thenReturn(Collections.singletonMap("accessToken",
		                                                               Collections.singletonList("")));
		registration.modifyHandshake(registration, request, null);
		assertFalse(registration.getUserProperties().containsKey("accessToken"));

		when(request.getHeaders()).thenReturn(Collections.singletonMap("accessToken",
		                                                               Collections.singletonList(null)));
		registration.modifyHandshake(registration, request, null);
		assertFalse(registration.getUserProperties().containsKey("accessToken"));

		when(request.getHeaders()).thenReturn(null);
		registration.modifyHandshake(registration, request, null);
		assertFalse(registration.getUserProperties().containsKey("accessToken"));
	}

	@Test
	void messageDeliveryTest() throws Exception {
		UserAuthenticator auth = new TestAuthenticator();
		try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
			context.registerBean(UserAuthenticator.class, () -> auth);
			context.refresh();
			registration.setBeanFactory(context.getBeanFactory());
			verifyDelivery(auth);
		}
	}

	private void verifyDelivery(UserAuthenticator auth) throws Exception {
		ChatServerWs endpoint = registration.getEndpointInstance(ChatServerWs.class);
		assertNotSame(endpoint, registration.getEndpointInstance(ChatServerWs.class));
		HandshakeRequest handshake = mock(HandshakeRequest.class);
		when(handshake.getHeaders()).thenReturn(Collections.singletonMap("accesstoken", Collections.singletonList("speer")));
		registration.modifyHandshake(registration, handshake, null);
		Session session = mock(Session.class);
		when(session.getUserProperties()).thenReturn(new HashMap<>(registration.getUserProperties()));
		when(session.isOpen()).thenReturn(true);
		RemoteEndpoint.Async remote = mock(RemoteEndpoint.Async.class);
		when(session.getAsyncRemote()).thenReturn(remote);
		List<JsonObject> events = new ArrayList<>();
		when(remote.sendText(anyString())).thenAnswer(invocation -> {
			events.add(JsonParser.parseString(invocation.getArgument(0)).getAsJsonObject());
			return CompletableFuture.completedFuture(null);
		});

		ChatRecordRepository records = mock(ChatRecordRepository.class);
		when(records.save(any(ChatRecord.class))).thenAnswer(invocation -> {
			ChatRecord message = invocation.getArgument(0);
			message.setId(17);
			return message;
		});
		when(records.addTalkList("buyer", "peer")).thenReturn(1);
		ChatService service = new ChatService(records, new MessageStore(records), mock(ImageUploader.class), auth);
		MockMvc http = MockMvcBuilders.standaloneSetup(new ChatRecordController(service))
				.setMessageConverters(new GsonHttpMessageConverter()).build();
		try {
			endpoint.onOpen(session, registration);
			assertFalse(session.getUserProperties().containsKey("accessToken"));
			verify(session, never()).close();
			http.perform(post("/talk/message/text").header("accessToken", "cbuyer")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"receiver_id\":\"peer\",\"talk_type\":1,\"text\":\"hello\"}"))
					.andExpect(status().isOk());
			assertEquals(2, events.size());
			assertEquals("event_talk_list", events.get(0).get("event").getAsString());
			assertEquals("event_talk", events.get(1).get("event").getAsString());
			JsonObject content = events.get(1).getAsJsonObject("content");
			assertEquals("buyer", content.get("sender_id").getAsString());
			assertEquals("peer", content.get("receiver_id").getAsString());
			assertEquals("hello", content.getAsJsonObject("data").get("content").getAsString());
			verify(records).updateChatRecord(17);
			WebSocketUtil.addSession(new UserInfo(true, "peer"), session);
			verify(session, never()).close();
			http.perform(get("/talk/list/10").header("accessToken", "speer")).andExpect(status().isOk());
			verify(records).getTalkRank("peer", true, 10);
		} finally {
			endpoint.onClose(session, null);
		}
	}

	/**
	 * 并发提交不同身份的文本消息，检查角色、内容和接收方不会跨请求混用。
	 * 只验证应用层，真实数据库并发写入由 ChatApplicationTests 单独覆盖。
	 */
	@Test
	void concurrentRequestsTest() throws Exception {
		ChatRecordRepository records = mock(ChatRecordRepository.class);
		Set<String> saved = ConcurrentHashMap.newKeySet();
		when(records.save(any(ChatRecord.class))).thenAnswer(invocation -> {
			ChatRecord message = invocation.getArgument(0);
			assertEquals("shop", message.getShopId());
			assertEquals(message.getBuyerId(), message.getContent());
			assertTrue(saved.add(message.getBuyerId()));
			return message;
		});
		ChatService service = new ChatService(records, new MessageStore(records),
				mock(ImageUploader.class), new TestAuthenticator());
		MockMvc http = MockMvcBuilders.standaloneSetup(new ChatRecordController(service))
				.setMessageConverters(new GsonHttpMessageConverter()).build();
		ExecutorService pool = Executors.newFixedThreadPool(8);
		try {
			List<Callable<Void>> requests = new ArrayList<>();
			for (int i = 0; i < 200; i++) {
				String id = "buyer" + i;
				requests.add(() -> {
					http.perform(post("/talk/message/text").header("accessToken", "c" + id)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"receiver_id\":\"shop\",\"talk_type\":1,\"text\":\"" + id + "\"}"))
							.andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200));
					return null;
				});
			}
			for (Future<Void> future : pool.invokeAll(requests, 30, TimeUnit.SECONDS)) {
				future.get();
			}
			assertEquals(200, saved.size());
			verify(records, never()).updateChatRecord(any());
		} finally {
			pool.shutdownNow();
		}
	}
}
