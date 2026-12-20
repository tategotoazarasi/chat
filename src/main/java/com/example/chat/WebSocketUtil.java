package com.example.chat;

import com.example.chat.datastructures.ChatRecordData;
import com.example.chat.datastructures.EventTalk;
import com.example.chat.datastructures.EventTalkList;
import com.google.gson.Gson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.websocket.Session;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 单节点在线连接表与事件推送工具。
 *
 * <p>以不可变的角色和 ID 组合为键，每个账号在单进程内最多保留一条活动连接。
 * 所有写入操作对同一会话串行化，并使用有限等待时间，防止慢客户端阻塞业务线程。</p>
 */
public final class WebSocketUtil {
	/**
	 * 推送失败时的调试日志，不包含令牌、消息内容或底层异常细节。
	 */
	private static final Logger                             LOG      = LoggerFactory.getLogger(WebSocketUtil.class);
	/**
	 * 在线连接映射，键包含登录角色，因此同一 ID 的买家和商家互不覆盖。
	 */
	private static final ConcurrentMap<UserInfo, Session> SESSIONS = new ConcurrentHashMap<>();
	/**
	 * 事件序列化器，Gson 默认忽略值为 null 的字段。
	 */
	private static final Gson                               GSON     = new Gson();

	/**
	 * 工具类不允许实例化。
	 */
	private WebSocketUtil() {
	}

	/**
	 * 注册新连接并替换同一用户的旧连接。
	 *
	 * <p>先发布新连接再关闭旧连接，确保旧连接迟到的关闭回调无法移除新连接。</p>
	 *
	 * @param user    连接对应的用户身份
	 * @param session 新建立的 WebSocket 会话
	 */
	static void addSession(UserInfo user, Session session) {
		Session previous = SESSIONS.put(user, session);
		if (previous != null && previous != session) {
			close(previous);
		}
	}

	/**
	 * 仅在用户和连接均匹配时删除映射，避免旧连接误删新连接。
	 *
	 * @param user    用户身份
	 * @param session 待移除的会话
	 */
	static void deleteSession(UserInfo user, Session session) {
		SESSIONS.remove(user, session);
	}

	/**
	 * 关闭已失效的连接，容忍容器先行关闭的情况。
	 *
	 * @param session 待关闭的会话
	 */
	static void close(Session session) {
		try {
			if (session.isOpen()) {
				session.close();
			}
		} catch (IOException | IllegalStateException e) {
			LOG.debug("WebSocket close failed");
		}
	}

	/**
	 * 向指定用户推送聊天消息事件。
	 *
	 * <p>事件内容按消息方向组装，不以接收推送的用户推断发送方，
	 * 因此发送者回显与接收者推送使用同一份数据格式。</p>
	 *
	 * @param user   推送目标，可能是发送者本人
	 * @param record 已保存的聊天记录
	 * @return 连接写入完成时返回 true，仅表示写入成功，不表示对方已读
	 */
	static boolean sendChatRecord(UserInfo user, ChatRecord record) {
		Session session = SESSIONS.get(user);
		if (session == null) {
			return false;
		}
		ChatRecordData data = record.toChatRecordData();
		return send(session, new EventTalk("event_talk",
		                                   new EventTalk.Content(data, data.getReceiverId(), data.getUserId(),
		                                                         data.getTalkType())));
	}

	/**
	 * 对会话双方分别按联系人视角生成列表项并推送。
	 *
	 * @param user   推送目标
	 * @param record 触发列表更新的最新消息
	 */
	static void sendEventTalkList(UserInfo user, ChatRecord record) {
		Session session = SESSIONS.get(user);
		if (session != null) {
			send(session, new EventTalkList("event_talk_list", record.toTalkListResponseData(user.isShop())));
		}
	}

	/**
	 * 向单个会话发送 JSON 事件。
	 *
	 * <p>同一连接串行写入，等待单次异步发送完成最多五秒。
	 * 超时、执行失败或运行时异常会关闭连接；线程被中断时恢复中断标记并交由上层决定后续处理。</p>
	 *
	 * @param session 目标会话
	 * @param event   待序列化的事件对象
	 * @return 写入完成时返回 true；会话已关闭、超时、失败或被中断时返回 false
	 */
	static boolean send(Session session, Object event) {
		synchronized (session) {
			try {
				if (!session.isOpen()) {
					return false;
				}
				session.getAsyncRemote().sendText(GSON.toJson(event)).get(5, TimeUnit.SECONDS);
				return true;
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} catch (ExecutionException | TimeoutException | RuntimeException e) {
				LOG.debug("WebSocket send failed");
				close(session);
			}
			return false;
		}
	}
}
