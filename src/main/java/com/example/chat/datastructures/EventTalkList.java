package com.example.chat.datastructures;

/**
 * 新会话或恢复已删除会话时推送的列表更新事件。
 *
 * <p>事件名称为 {@code event_talk_list}，内容为当前查看者视角下的会话摘要。</p>
 */
public class EventTalkList {
	/**
	 * 事件名称。
	 */
	private String       event;
	/**
	 * 会话列表项。
	 */
	private TalkListData content;

	/**
	 * 创建会话列表更新事件。
	 *
	 * @param event   事件名称
	 * @param content 会话列表项
	 */
	public EventTalkList(String event, TalkListData content) {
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
	 * 获取会话列表项。
	 *
	 * @return 会话列表项
	 */
	public TalkListData getContent() {
		return content;
	}

	/**
	 * 设置会话列表项。
	 *
	 * @param content 会话列表项
	 */
	public void setContent(TalkListData content) {
		this.content = content;
	}
}
