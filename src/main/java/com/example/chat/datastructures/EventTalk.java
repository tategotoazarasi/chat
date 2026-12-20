package com.example.chat.datastructures;

import com.google.gson.annotations.SerializedName;

/**
 * WebSocket 聊天消息事件。
 *
 * <p>通过 {@code event_talk} 事件把新消息推送给发送者和接收者，
 * {@code content} 中同时包含消息数据和收发双方 ID。</p>
 */
public class EventTalk {
	/**
	 * 事件名称。
	 */
	private String  event;
	/**
	 * 事件内容。
	 */
	private Content content;

	/**
	 * 创建聊天消息事件。
	 *
	 * @param event   事件名称
	 * @param content 事件内容
	 */
	public EventTalk(String event, Content content) {
		this.event   = event;
		this.content = content;
	}

	/**
	 * 获取事件名称。
	 *
	 * @return 事件名称
	 */
	public String getEvent() {
		return event;
	}

	/**
	 * 设置事件名称。
	 *
	 * @param event 事件名称
	 */
	public void setEvent(String event) {
		this.event = event;
	}

	/**
	 * 获取事件内容。
	 *
	 * @return 事件内容
	 */
	public Content getContent() {
		return content;
	}

	/**
	 * 设置事件内容。
	 *
	 * @param content 事件内容
	 */
	public void setContent(Content content) {
		this.content = content;
	}

	/**
	 * 聊天消息事件内容。
	 */
	public static class Content {
		/**
		 * 按消息类型生成的消息数据。
		 */
		private ChatRecordData data;
		/**
		 * 接收者 ID。
		 */
		@SerializedName("receiver_id")
		private String         receiverId;
		/**
		 * 发送者 ID。
		 */
		@SerializedName("sender_id")
		private String         senderId;
		/**
		 * 会话类型，当前固定为 1。
		 */
		@SerializedName("talk_type")
		private Integer        talkType;

		/**
		 * 创建聊天消息事件内容。
		 *
		 * @param data       已按消息类型生成的记录
		 * @param receiverId 接收者 ID
		 * @param senderId   发送者 ID
		 * @param talkType   会话类型，当前为 1
		 */
		public Content(ChatRecordData data, String receiverId, String senderId, Integer talkType) {
			this.data       = data;
			this.receiverId = receiverId;
			this.senderId   = senderId;
			this.talkType   = talkType;
		}

		/**
		 * 获取消息数据。
		 *
		 * @return 消息数据
		 */
		public ChatRecordData getData() {
			return data;
		}

		/**
		 * 设置消息数据。
		 *
		 * @param data 消息数据
		 */
		public void setData(ChatRecordData data) {
			this.data = data;
		}

		/**
		 * 获取接收者 ID。
		 *
		 * @return 接收者 ID
		 */
		public String getReceiverId() {
			return receiverId;
		}

		/**
		 * 设置接收者 ID。
		 *
		 * @param receiverId 接收者 ID
		 */
		public void setReceiverId(String receiverId) {
			this.receiverId = receiverId;
		}

		/**
		 * 获取发送者 ID。
		 *
		 * @return 发送者 ID
		 */
		public String getSenderId() {
			return senderId;
		}

		/**
		 * 设置发送者 ID。
		 *
		 * @param senderId 发送者 ID
		 */
		public void setSenderId(String senderId) {
			this.senderId = senderId;
		}

		/**
		 * 获取会话类型。
		 *
		 * @return 会话类型，当前为 1
		 */
		public Integer getTalkType() {
			return talkType;
		}

		/**
		 * 设置会话类型。
		 *
		 * @param talkType 会话类型
		 */
		public void setTalkType(Integer talkType) {
			this.talkType = talkType;
		}
	}
}
