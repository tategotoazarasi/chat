package com.example.chat.datastructures;

import com.google.gson.annotations.SerializedName;

/**
 * {@code POST /talk/message/text} 文本消息请求。
 */
public class TalkMessageTextRequest {
	/**
	 * 接收者 ID。
	 */
	@SerializedName("receiver_id")
	private String  receiverId;
	/**
	 * 会话类型，当前固定为 1。
	 */
	@SerializedName("talk_type")
	private Integer talkType;
	/**
	 * 消息文本。
	 */
	private String  text;

	/**
	 * 创建文本消息请求。
	 *
	 * @param receiverId 接收者 ID
	 * @param talkType   会话类型，当前为 1
	 * @param text       消息文本
	 */
	public TalkMessageTextRequest(String receiverId, Integer talkType, String text) {
		this.receiverId = receiverId;
		this.talkType   = talkType;
		this.text       = text;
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

	/**
	 * 获取消息文本。
	 *
	 * @return 消息文本
	 */
	public String getText() {
		return text;
	}

	/**
	 * 设置消息文本。
	 *
	 * @param text 消息文本
	 */
	public void setText(String text) {
		this.text = text;
	}
}
