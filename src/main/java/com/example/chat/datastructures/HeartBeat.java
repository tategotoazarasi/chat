package com.example.chat.datastructures;

/**
 * 心跳事件。
 *
 * <p>服务端收到客户端 {@code {"event":"heartbeat"}} 后回复
 * {@code {"event":"heartbeat","content":"pong"}}。</p>
 */
public class HeartBeat {
	/**
	 * 事件名称。
	 */
	private String event;
	/**
	 * 事件内容。
	 */
	private String content;

	/**
	 * 创建心跳事件。
	 *
	 * @param event   事件名称
	 * @param content 事件内容
	 */
	public HeartBeat(String event, String content) {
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
	public String getContent() {
		return content;
	}

	/**
	 * 设置事件内容。
	 *
	 * @param content 事件内容
	 */
	public void setContent(String content) {
		this.content = content;
	}
}
