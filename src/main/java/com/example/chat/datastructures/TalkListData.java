package com.example.chat.datastructures;

import com.google.gson.annotations.SerializedName;

/**
 * 会话摘要。
 *
 * <p>按当前查看者的身份提供对方 ID、会话列表 ID 和最新消息摘要，
 * 同一会话对买家和商家生成不同的 {@code receiver_id}。</p>
 */
public class TalkListData {
	/**
	 * 对方头像。
	 */
	private String  avatar;
	/**
	 * 会话列表 ID，由买家 ID 与商家 ID 拼接而成。
	 */
	private String  id;
	/**
	 * 最新消息摘要，图片消息使用固定占位文字。
	 */
	@SerializedName("msg_text")
	private String  msgText;
	/**
	 * 对方名称。
	 */
	private String  name;
	/**
	 * 对方 ID。
	 */
	@SerializedName("receiver_id")
	private String  receiverId;
	/**
	 * 会话最后更新时间。
	 */
	@SerializedName("updated_at")
	private String  updatedAt;
	/**
	 * 会话类型，当前固定为 1。
	 */
	@SerializedName("talk_type")
	private Integer talkType;

	/**
	 * 创建会话摘要。
	 *
	 * @param avatar     对方头像
	 * @param id         会话列表 ID
	 * @param msgText    最新消息摘要
	 * @param name       对方名称
	 * @param receiverId 对方 ID
	 * @param updatedAt  最后更新时间
	 * @param talkType   会话类型，当前为 1
	 */
	public TalkListData(String avatar,
	                    String id,
	                    String msgText,
	                    String name,
	                    String receiverId,
	                    String updatedAt,
	                    Integer talkType) {
		this.avatar     = avatar;
		this.id         = id;
		this.msgText    = msgText;
		this.name       = name;
		this.receiverId = receiverId;
		this.updatedAt  = updatedAt;
		this.talkType   = talkType;
	}

	/**
	 * 获取对方头像。
	 *
	 * @return 头像地址或空字符串
	 */
	public String getAvatar() {
		return avatar;
	}

	/**
	 * 设置对方头像。
	 *
	 * @param avatar 头像地址或空字符串
	 */
	public void setAvatar(String avatar) {
		this.avatar = avatar;
	}

	/**
	 * 获取会话列表 ID。
	 *
	 * @return 会话列表 ID
	 */
	public String getId() {
		return id;
	}

	/**
	 * 设置会话列表 ID。
	 *
	 * @param id 会话列表 ID
	 */
	public void setId(String id) {
		this.id = id;
	}

	/**
	 * 获取最新消息摘要。
	 *
	 * @return 最新消息摘要
	 */
	public String getMsgText() {
		return msgText;
	}

	/**
	 * 设置最新消息摘要。
	 *
	 * @param msgText 最新消息摘要
	 */
	public void setMsgText(String msgText) {
		this.msgText = msgText;
	}

	/**
	 * 获取对方名称。
	 *
	 * @return 对方名称
	 */
	public String getName() {
		return name;
	}

	/**
	 * 设置对方名称。
	 *
	 * @param name 对方名称
	 */
	public void setName(String name) {
		this.name = name;
	}

	/**
	 * 获取对方 ID。
	 *
	 * @return 对方 ID
	 */
	public String getReceiverId() {
		return receiverId;
	}

	/**
	 * 设置对方 ID。
	 *
	 * @param receiverId 对方 ID
	 */
	public void setReceiverId(String receiverId) {
		this.receiverId = receiverId;
	}

	/**
	 * 获取最后更新时间。
	 *
	 * @return 格式化后的更新时间
	 */
	public String getUpdatedAt() {
		return updatedAt;
	}

	/**
	 * 设置最后更新时间。
	 *
	 * @param updatedAt 格式化后的更新时间
	 */
	public void setUpdatedAt(String updatedAt) {
		this.updatedAt = updatedAt;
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
