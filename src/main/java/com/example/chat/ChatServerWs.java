package com.example.chat;

import com.example.chat.datastructures.HeartBeat;
import com.example.chat.exceptions.ForbiddenException;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import javax.websocket.CloseReason;
import javax.websocket.Endpoint;
import javax.websocket.EndpointConfig;
import javax.websocket.MessageHandler;
import javax.websocket.Session;

/**
 * 单条聊天 WebSocket 连接的生命周期处理器。
 *
 * <p>认证失败或握手属性异常时立即关闭连接；畸形心跳帧不会触发业务操作或断开健康连接。
 * 用户被新连接替换后，旧连接的关闭回调只能清理自身映射，不能移除新连接。</p>
 */
public class ChatServerWs extends Endpoint {
	/**
	 * 用户认证器。
	 */
	private final UserAuthenticator authenticator;
	/**
	 * 当前连接认证通过后的用户身份，认证失败时为 null。
	 */
	private       UserInfo          user;

	/**
	 * 创建单连接端点实例。
	 *
	 * @param authenticator 用户认证器
	 */
	public ChatServerWs(UserAuthenticator authenticator) {
		this.authenticator = authenticator;
	}

	/**
	 * 校验握手凭据，限制心跳帧大小，再将连接加入在线用户表。
	 *
	 * <p>令牌从连接属性中取出后立即移除；任何认证或初始化异常都会清理状态并关闭连接。</p>
	 *
	 * @param session 当前 WebSocket 会话
	 * @param config  端点配置
	 */
	@Override
	public void onOpen(Session session, EndpointConfig config) {
		try {
			user = authenticator.authenticate((String) session.getUserProperties().remove("accessToken"));
			session.setMaxTextMessageBufferSize(4096);
			session.addMessageHandler(String.class,
			                          (MessageHandler.Whole<String>) message -> onMessage(session, message));
			WebSocketUtil.addSession(user, session);
		} catch (ForbiddenException | RuntimeException e) {
			user = null;
			WebSocketUtil.close(session);
		}
	}

	/**
	 * 正常关闭和异常关闭均允许重复清理。
	 *
	 * @param session 已关闭的会话
	 * @param reason  关闭原因，可能为 null
	 */
	@Override
	public void onClose(Session session, CloseReason reason) {
		if (user != null) {
			WebSocketUtil.deleteSession(user, session);
		}
	}

	/**
	 * 连接异常时清理在线状态并关闭会话。
	 *
	 * <p>不记录底层异常中的请求或凭据信息，避免敏感内容进入日志。</p>
	 *
	 * @param session 发生错误的会话
	 * @param error   底层异常
	 */
	@Override
	public void onError(Session session, Throwable error) {
		onClose(session, null);
		WebSocketUtil.close(session);
	}

	/**
	 * 处理客户端文本帧，仅响应 JSON 对象中的 {@code heartbeat} 事件。
	 *
	 * <p>非 JSON、非对象、缺少事件或事件值不是 {@code heartbeat} 的帧均被忽略；
	 * 解析失败不会关闭连接，方便客户端继续使用同一连接。</p>
	 *
	 * @param session 收到消息的会话
	 * @param message 客户端发送的原始文本，可能为 null
	 */
	public void onMessage(Session session, String message) {
		if (message == null) {
			return;
		}
		try {
			JsonElement json  = JsonParser.parseString(message);
			JsonElement event = json.isJsonObject() ? json.getAsJsonObject().get("event") : null;
			if (event != null && event.isJsonPrimitive() && "heartbeat".equals(event.getAsString())) {
				WebSocketUtil.send(session, new HeartBeat("heartbeat", "pong"));
			}
		} catch (JsonParseException ignored) {
			// 忽略畸形帧，保持已认证连接可用。
		}
	}
}
