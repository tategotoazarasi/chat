package com.example.chat.datastructures;

import com.google.gson.annotations.SerializedName;

/**
 * 返回给前端的聊天记录数据。
 *
 * <p>同时用于 HTTP 历史记录列表和 WebSocket {@code event_talk} 推送。
 * 字段值为 null 时由 Gson 默认策略省略：文本消息只带 {@code content}，
 * 图片消息只带 {@code file}。</p>
 */
public class ChatRecordData {
	/**
	 * 发送者头像。
	 */
	private String  avatar;
	/**
	 * 图片消息的文件信息，文本消息为 null。
	 */
	private File    file;
	/**
	 * 文本消息内容，图片消息为 null。
	 */
	private String  content;
	/**
	 * 消息创建时间，格式为 {@code yyyy-MM-dd HH:mm:ss}。
	 */
	@SerializedName("created_at")
	private String  createdAt;
	/**
	 * 消息主键。
	 */
	private Integer id;
	/**
	 * 消息类型：1 为文本，2 为图片，3 为卡片。
	 */
	@SerializedName("msg_type")
	private Integer msgType;
	/**
	 * 发送者昵称。
	 */
	private String  nickname;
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
	 * 发送者 ID。
	 */
	@SerializedName("user_id")
	private String  userId;

	/**
	 * 创建聊天记录数据。
	 *
	 * @param avatar     发送者头像
	 * @param file       图片消息的文件信息，文本消息为 null
	 * @param content    文本消息内容，图片消息为 null
	 * @param createdAt  消息创建时间
	 * @param id         消息主键
	 * @param msgType    消息类型：1 为文本，2 为图片，3 为卡片
	 * @param nickname   发送者昵称
	 * @param receiverId 接收者 ID
	 * @param talkType   会话类型，当前为 1
	 * @param userId     发送者 ID
	 */
	public ChatRecordData(String avatar,
	                      File file,
	                      String content,
	                      String createdAt,
	                      Integer id,
	                      Integer msgType,
	                      String nickname,
	                      String receiverId,
	                      Integer talkType,
	                      String userId) {
		this.avatar     = avatar;
		this.file       = file;
		this.content    = content;
		this.createdAt  = createdAt;
		this.id         = id;
		this.msgType    = msgType;
		this.nickname   = nickname;
		this.receiverId = receiverId;
		this.talkType   = talkType;
		this.userId     = userId;
	}

	/**
	 * 获取发送者头像。
	 *
	 * @return 头像地址或空字符串
	 */
	public String getAvatar() {
		return avatar;
	}

	/**
	 * 设置发送者头像。
	 *
	 * @param avatar 头像地址或空字符串
	 */
	public void setAvatar(String avatar) {
		this.avatar = avatar;
	}

	/**
	 * 获取图片文件信息。
	 *
	 * @return 图片文件信息，文本消息为 null
	 */
	public File getFile() {
		return file;
	}

	/**
	 * 设置图片文件信息。
	 *
	 * @param file 图片文件信息
	 */
	public void setFile(File file) {
		this.file = file;
	}

	/**
	 * 获取文本消息内容。
	 *
	 * @return 文本内容，图片消息为 null
	 */
	public String getContent() {
		return content;
	}

	/**
	 * 设置文本消息内容。
	 *
	 * @param content 文本内容
	 */
	public void setContent(String content) {
		this.content = content;
	}

	/**
	 * 获取消息创建时间。
	 *
	 * @return 格式化后的创建时间
	 */
	public String getCreatedAt() {
		return createdAt;
	}

	/**
	 * 设置消息创建时间。
	 *
	 * @param createdAt 格式化后的创建时间
	 */
	public void setCreatedAt(String createdAt) {
		this.createdAt = createdAt;
	}

	/**
	 * 获取消息主键。
	 *
	 * @return 消息主键
	 */
	public Integer getId() {
		return id;
	}

	/**
	 * 设置消息主键。
	 *
	 * @param id 消息主键
	 */
	public void setId(Integer id) {
		this.id = id;
	}

	/**
	 * 获取消息类型。
	 *
	 * @return 1 为文本，2 为图片，3 为卡片
	 */
	public Integer getMsgType() {
		return msgType;
	}

	/**
	 * 设置消息类型。
	 *
	 * @param msgType 消息类型
	 */
	public void setMsgType(Integer msgType) {
		this.msgType = msgType;
	}

	/**
	 * 获取发送者昵称。
	 *
	 * @return 发送者昵称
	 */
	public String getNickname() {
		return nickname;
	}

	/**
	 * 设置发送者昵称。
	 *
	 * @param nickname 发送者昵称
	 */
	public void setNickname(String nickname) {
		this.nickname = nickname;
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
	 * 获取发送者 ID。
	 *
	 * @return 发送者 ID
	 */
	public String getUserId() {
		return userId;
	}

	/**
	 * 设置发送者 ID。
	 *
	 * @param userId 发送者 ID
	 */
	public void setUserId(String userId) {
		this.userId = userId;
	}

	/**
	 * 图片消息文件信息。
	 */
	public static class File {
		/**
		 * 图片访问路径或地址。
		 */
		private String url;

		/**
		 * 创建图片文件信息。
		 *
		 * @param url 图片访问路径或地址
		 */
		public File(String url) {
			this.url = url;
		}

		/**
		 * 获取图片访问路径。
		 *
		 * @return 图片访问路径或地址
		 */
		public String getUrl() {
			return url;
		}

		/**
		 * 设置图片访问路径。
		 *
		 * @param url 图片访问路径或地址
		 */
		public void setUrl(String url) {
			this.url = url;
		}
	}
}
