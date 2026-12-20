package com.example.chat;

import com.example.chat.datastructures.HeartBeat;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.websocket.MessageHandler;
import javax.websocket.RemoteEndpoint;
import javax.websocket.Session;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 覆盖 WebSocket 握手、消息处理器注册、心跳、会话清理、超时、线程中断和写入失败路径。
 */
class WebSocketTests {
	private final Session              session = mock(Session.class);
	private final RemoteEndpoint.Async remote  = mock(RemoteEndpoint.Async.class);
	private final ChatServerWs         server  = new ChatServerWs(new TestAuthenticator());
	private final HeartBeat            event   = new HeartBeat("heartbeat", "pong");

	private void connect(String token) {
		Map<String, Object> properties = new HashMap<>();
		properties.put("accessToken", token);
		when(session.getUserProperties()).thenReturn(properties);
		when(session.isOpen()).thenReturn(true);
		when(session.getAsyncRemote()).thenReturn(remote);
		server.onOpen(session, null);
		assertFalse(properties.containsKey("accessToken"));
	}

	@Test
	void rejectInvalidTokenTest() throws Exception {
		connect("invalid");
		verify(session).close();
		server.onClose(session, null);
	}

	@Test
	void runtimeOpenFailureClosesSessionTest() throws Exception {
		when(session.getUserProperties()).thenThrow(new IllegalStateException("broken properties"));
		when(session.isOpen()).thenReturn(true);
		server.onOpen(session, null);
		verify(session).close();
	}

	@Test
	@SuppressWarnings("unchecked")
	void registeredMessageHandlerTest() throws Exception {
		connect("cws");
		ArgumentCaptor<MessageHandler.Whole<String>> handler = ArgumentCaptor.forClass(MessageHandler.Whole.class);
		verify(session).addMessageHandler(eq(String.class), handler.capture());
		when(remote.sendText(anyString())).thenReturn(CompletableFuture.completedFuture(null));
		handler.getValue().onMessage("{\"event\":\"heartbeat\"}");
		verify(remote).sendText(contains("pong"));
		server.onClose(session, null);
	}

	@Test
	void heartbeatAndCleanupTest() throws Exception {
		connect("cws");
		try {
			when(remote.sendText(anyString())).thenReturn(CompletableFuture.completedFuture(null));
			for (String frame : new String[]{"{", "[]", "{}", "{\"event\":[]}", "{\"event\":\"other\"}"}) {
				server.onMessage(session, frame);
			}
			server.onMessage(session, null);
			verifyNoInteractions(remote);
			server.onMessage(session, "{\"event\":\"heartbeat\"}");
			verify(remote).sendText(contains("pong"));
			server.onError(session, new IOException());
			verify(session).close();
			assertFalse(WebSocketUtil.sendChatRecord(new UserInfo(false, "ws"), new ChatRecord()));
		} finally {
			server.onClose(session, null);
		}
	}

	@Test
	void closedAndFailedSessionTest() throws Exception {
		assertFalse(WebSocketUtil.send(session, event));
		WebSocketUtil.close(session);
		verify(session, never()).close();
		when(session.isOpen()).thenReturn(true);
		when(session.getAsyncRemote()).thenReturn(remote);
		when(remote.sendText(anyString())).thenThrow(new IllegalStateException());
		doThrow(new IOException()).when(session).close();
		assertFalse(WebSocketUtil.send(session, event));
		verify(session).close();
	}

	@Test
	void sameSessionReplacementDoesNotCloseTest() throws Exception {
		UserInfo user = new UserInfo(false, "same");
		when(session.isOpen()).thenReturn(true);
		WebSocketUtil.addSession(user, session);
		WebSocketUtil.addSession(user, session);
		try {
			verify(session, never()).close();
		} finally {
			WebSocketUtil.deleteSession(user, session);
		}
	}

	@Test
	@SuppressWarnings("unchecked")
	void timeoutAndInterruptTest() throws Exception {
		when(session.isOpen()).thenReturn(true);
		when(session.getAsyncRemote()).thenReturn(remote);
		Future<Void> pending = mock(Future.class);
		when(remote.sendText(anyString())).thenReturn(pending);
		when(pending.get(5, TimeUnit.SECONDS)).thenThrow(new TimeoutException())
		                                      .thenThrow(new ExecutionException(new IOException()))
		                                      .thenThrow(new InterruptedException());
		assertFalse(WebSocketUtil.send(session, event));
		assertFalse(WebSocketUtil.send(session, event));
		verify(session, times(2)).close();
		try {
			assertFalse(WebSocketUtil.send(session, event));
			assertTrue(Thread.currentThread().isInterrupted());
		} finally {
			Thread.interrupted();
		}
	}
}
