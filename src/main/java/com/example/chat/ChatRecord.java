package com.example.chat;

import com.example.chat.datastructures.ChatRecordData;
import com.example.chat.datastructures.TalkListData;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * 聊天记录实体，对应 {@code chat_record} 表。
 *
 * <p>每条记录同时保存买卖双方、消息方向与投递状态。消息方向决定发送者和接收者，
 * 因此生成 WebSocket 事件或历史记录响应时不需要额外查询接收方信息。</p>
 */
@Entity
public class ChatRecord {
	/**
	 * 文本消息类型。
	 */
	public static final int TYP_TEXT = 1;
	/**
	 * 图片消息类型。
	 */
	public static final int TYP_IMG  = 2;
	/**
	 * 卡片消息类型，当前接口不主动创建，但保留以兼容数据结构。
	 */
	public static final int TYP_CARD = 3;

	/**
	 * 对外展示时间统一使用 UTC+8，格式为 {@code yyyy-MM-dd HH:mm:ss}。
	 */
	private static final ZoneOffset      DISPLAY_ZONE = ZoneOffset.ofHours(8);
	/**
	 * 线程安全的时间格式化器，复用于 HTTP 历史响应和 WebSocket 推送。
	 */
	private static final DateTimeFormatter TIME       =
			DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(DISPLAY_ZONE);

	/**
	 * 自增消息主键，保存前为 null。
	 */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer id;
	/**
	 * 买家 ID。
	 */
	private String  buyerId;
	/**
	 * 商家 ID。
	 */
	private String  shopId;
	/**
	 * 消息创建时间，Unix 毫秒时间戳。
	 */
	private long    timestamp;
	/**
	 * 消息内容：文本消息为正文，图片消息为文件地址。
	 */
	private String  content;
	/**
	 * 消息类型，取值为 {@link #TYP_TEXT}、{@link #TYP_IMG} 或 {@link #TYP_CARD}。
	 */
	private int     type;
	/**
	 * 是否已成功写入接收者的 WebSocket 连接；离线消息保持 false，仍可通过历史接口读取。
	 */
	private boolean sent;
	/**
	 * 消息方向。true 表示从买家到商家，false 表示从商家到买家。
	 */
	private boolean direction;

	/**
	 * 供 JPA 使用的无参构造函数。
	 */
	public ChatRecord() {
	}

	/**
	 * 创建包含全部属性的聊天记录。
	 *
	 * @param id        消息主键，未保存时为 null
	 * @param buyerId   买家 ID
	 * @param shopId    商家 ID
	 * @param timestamp 创建时间，Unix 毫秒时间戳
	 * @param content   文本内容或图片地址
	 * @param type      消息类型
	 * @param sent      是否已写入接收者连接
	 * @param direction 消息方向，true 为买家发给商家
	 */
	public ChatRecord(Integer id,
	                  String buyerId,
	                  String shopId,
	                  long timestamp,
	                  String content,
	                  int type,
	                  boolean sent,
	                  boolean direction) {
		this.id        = id;
		this.buyerId   = buyerId;
		this.shopId    = shopId;
		this.timestamp = timestamp;
		this.content   = content;
		this.type      = type;
		this.sent      = sent;
		this.direction = direction;
	}

	/**
	 * 创建尚未持久化的聊天记录。
	 *
	 * @param buyerId   买家 ID
	 * @param shopId    商家 ID
	 * @param timestamp 创建时间，Unix 毫秒时间戳
	 * @param content   文本内容或图片地址
	 * @param type      消息类型
	 * @param sent      是否已写入接收者连接
	 * @param direction 消息方向，true 为买家发给商家
	 */
	public ChatRecord(String buyerId,
	                  String shopId,
	                  long timestamp,
	                  String content,
	                  int type,
	                  boolean sent,
	                  boolean direction) {
		this(null, buyerId, shopId, timestamp, content, type, sent, direction);
	}

	/**
	 * 获取消息主键。
	 *
	 * @return 消息主键，未保存时为 null
	 */
	public Integer getId() {
		return id;
	}

	/**
	 * 设置消息主键，通常由 JPA 在保存后回填。
	 *
	 * @param id 消息主键
	 */
	public void setId(Integer id) {
		this.id = id;
	}

	/**
	 * 获取买家 ID。
	 *
	 * @return 买家 ID
	 */
	public String getBuyerId() {
		return buyerId;
	}

	/**
	 * 设置买家 ID。
	 *
	 * @param buyerId 买家 ID
	 */
	public void setBuyerId(String buyerId) {
		this.buyerId = buyerId;
	}

	/**
	 * 获取商家 ID。
	 *
	 * @return 商家 ID
	 */
	public String getShopId() {
		return shopId;
	}

	/**
	 * 设置商家 ID。
	 *
	 * @param shopId 商家 ID
	 */
	public void setShopId(String shopId) {
		this.shopId = shopId;
	}

	/**
	 * 获取消息创建时间。
	 *
	 * @return Unix 毫秒时间戳
	 */
	public long getTimestamp() {
		return timestamp;
	}

	/**
	 * 设置消息创建时间。
	 *
	 * @param timestamp Unix 毫秒时间戳
	 */
	public void setTimestamp(long timestamp) {
		this.timestamp = timestamp;
	}

	/**
	 * 获取消息内容。
	 *
	 * @return 文本正文或图片地址
	 */
	public String getContent() {
		return content;
	}

	/**
	 * 设置消息内容。
	 *
	 * @param content 文本正文或图片地址
	 */
	public void setContent(String content) {
		this.content = content;
	}

	/**
	 * 获取消息类型。
	 *
	 * @return 消息类型
	 */
	public int getType() {
		return type;
	}

	/**
	 * 设置消息类型。
	 *
	 * @param type 消息类型
	 */
	public void setType(int type) {
		this.type = type;
	}

	/**
	 * 查询消息是否已成功写入接收者连接。
	 *
	 * @return 已写入接收者连接时返回 true
	 */
	public boolean isSent() {
		return sent;
	}

	/**
	 * 设置消息投递状态。
	 *
	 * @param sent 是否已写入接收者连接
	 */
	public void setSent(boolean sent) {
		this.sent = sent;
	}

	/**
	 * 获取消息方向。
	 *
	 * @return true 表示买家发给商家，false 表示商家发给买家
	 */
	public boolean getDirection() {
		return direction;
	}

	/**
	 * 设置消息方向。
	 *
	 * @param direction true 表示买家发给商家，false 表示商家发给买家
	 */
	public void setDirection(boolean direction) {
		this.direction = direction;
	}

	/**
	 * 已保存的消息按主键比较。未保存的消息没有主键，只与自身相等。
	 *
	 * @param other 待比较对象
	 * @return 同一对象或主键相同的已保存消息返回 true
	 */
	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof ChatRecord)) {
			return false;
		}
		return getId() != null && getId().equals(((ChatRecord) other).getId());
	}

	/**
	 * 使用稳定的实体类型哈希，避免数据库生成主键后改变哈希桶。
	 *
	 * @return 稳定的类型哈希值
	 */
	@Override
	public int hashCode() {
		return ChatRecord.class.hashCode();
	}

	/**
	 * 生成 HTTP 历史查询和 WebSocket 事件共用的数据。
	 *
	 * <p>发送者由消息方向确定，时间按 UTC+8 格式化。Gson 默认忽略空字段，
	 * 因此图片消息只带 {@code file}，普通消息只带 {@code content}。</p>
	 *
	 * @return 前端消息数据结构
	 */
	public ChatRecordData toChatRecordData() {
		boolean image = getType() == TYP_IMG;
		return new ChatRecordData("", image ? new ChatRecordData.File(getContent()) : null,
		                          image ? null : getContent(), TIME.format(Instant.ofEpochMilli(getTimestamp())),
		                          getId(),
		                          getType(), "", getDirection() ? getShopId() : getBuyerId(), Conversation.TALK_TYPE,
		                          getDirection() ? getBuyerId() : getShopId());
	}

	/**
	 * 生成会话摘要。
	 *
	 * <p>列表 ID 维持买卖双方 ID 直接拼接的历史协议格式；图片消息使用固定占位文字，
	 * 避免在会话列表中暴露内部文件地址。</p>
	 *
	 * @param isShop 当前查看者是否为商家
	 * @return 包含对方 ID、最后一条消息摘要和更新时间的列表项
	 */
	public TalkListData toTalkListResponseData(boolean isShop) {
		return new TalkListData("",
		                        this.getBuyerId() + this.getShopId(),
		                        this.getType() == TYP_IMG ? "[图片]" : this.getContent(),
		                        "",
		                        isShop ? this.getBuyerId() : this.getShopId(),
		                        TIME.format(Instant.ofEpochMilli(timestamp)),
		                        Conversation.TALK_TYPE);
	}
}
