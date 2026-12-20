package com.example.chat;

import com.example.chat.exceptions.BadRequestException;
import com.example.chat.exceptions.ForbiddenException;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * 一对一会话。
 *
 * <p>数据库始终按买家、商家的顺序保存会话主键，消息方向不影响会话身份。
 * 对外继续使用买家 ID 与商家 ID 直接拼接的列表 ID，只有在已知当前用户身份时才进行拆分，
 * 避免客户端伪造另一侧身份或通过相同拼接结果越权访问其他会话。</p>
 */
final class Conversation {
	/**
	 * 当前协议唯一支持的一对一会话类型。
	 */
	static final int TALK_TYPE = 1;

	/**
	 * 用户、商家 ID 的规范格式：1 至 20 位小写字母、数字、下划线或连字符。
	 * 使用小写规范形式，避免数据库排序规则忽略大小写而在线连接表区分大小写。
	 */
	private static final int     MAX_ID_LENGTH      = 20;
	/**
	 * 列表 ID 为两个身份拼接，最大长度为双方 ID 上限之和。
	 */
	private static final int     MAX_LIST_ID_LENGTH = MAX_ID_LENGTH * 2;
	/**
	 * 单条文本消息 UTF-8 编码的最大字节数，对应 MySQL TEXT 字段上限。
	 */
	private static final int     MAX_TEXT_BYTES     = 65535;
	/**
	 * 消息文本先按字符数限制，避免为明显超长的输入分配编码缓冲区。
	 */
	private static final int     MAX_TEXT_CHARS     = 65535;
	/**
	 * 单页历史或会话列表允许的最大记录数。
	 */
	private static final int     MAX_PAGE_SIZE      = 100;
	/**
	 * 合法身份 ID 的预编译正则表达式。
	 */
	private static final Pattern ID                 = Pattern.compile("[a-z0-9_-]{1," + MAX_ID_LENGTH + "}");

	/**
	 * 会话中的买家 ID。
	 */
	final String buyer;
	/**
	 * 会话中的商家 ID。
	 */
	final String shop;

	/**
	 * 创建按买家、商家顺序排列的会话。
	 *
	 * @param buyer 买家 ID
	 * @param shop  商家 ID
	 */
	private Conversation(String buyer, String shop) {
		this.buyer = buyer;
		this.shop  = shop;
	}

	/**
	 * 校验身份 ID 是否符合协议约束。
	 *
	 * @param id 待校验的用户或商家 ID
	 * @return 非空且匹配规范格式时返回 true
	 */
	static boolean validId(String id) {
		return id != null && ID.matcher(id).matches();
	}

	/**
	 * 由已认证身份确定会话双方，禁止请求指定自己的身份。
	 *
	 * <p>请求只提供对方 ID，当前用户是买家还是商家由认证结果决定，
	 * 因此客户端无法通过修改请求把自己伪装成会话的另一侧。</p>
	 *
	 * @param user 当前已认证用户
	 * @param peer 对方的规范 ID
	 * @return 按数据库主键顺序排列的会话
	 * @throws BadRequestException 对方 ID 不符合约束
	 */
	static Conversation of(UserInfo user, String peer) throws BadRequestException {
		if (!validId(peer)) {
			throw new BadRequestException();
		}
		return user.isShop() ? new Conversation(peer, user.getUid()) : new Conversation(user.getUid(), peer);
	}

	/**
	 * 将列表 ID 还原为两个独立的查询条件，防止相同拼接结果误删其他会话。
	 *
	 * <p>拆分时始终以当前登录用户的 ID 作为锚点：
	 * 买家要求 ID 以自己开头，商家要求 ID 以自己结尾，剩余部分作为对方 ID 再次走规范校验。</p>
	 *
	 * @param user 发起删除的用户
	 * @param id   列表返回的买家 ID 与商家 ID 拼接值
	 * @return 仅属于当前用户的会话
	 * @throws ForbiddenException  列表 ID 与当前用户身份不匹配
	 * @throws BadRequestException 缺少有效的对方 ID 或列表 ID 超长
	 */
	static Conversation fromList(UserInfo user, String id) throws BadRequestException, ForbiddenException {
		String uid = user.getUid();
		if (id == null || id.length() <= uid.length() || id.length() > MAX_LIST_ID_LENGTH) {
			throw new BadRequestException();
		}
		if (user.isShop() ? !id.endsWith(uid) : !id.startsWith(uid)) {
			throw new ForbiddenException();
		}
		return of(user, user.isShop() ? id.substring(0, id.length() - uid.length()) : id.substring(uid.length()));
	}

	/**
	 * 校验消息文本是否满足非空且不超过 MySQL TEXT 字节上限。
	 *
	 * <p>先检查字符数，再按 UTF-8 字节数检查，避免为超长输入分配编码缓冲区；
	 * 空白字符包括制表符与换行符，纯空白消息不允许发送。</p>
	 *
	 * @param text 待发送文本
	 * @throws BadRequestException 文本为空、仅含空白或超过长度上限
	 */
	static void checkText(String text) throws BadRequestException {
		if (text == null || text.length() > MAX_TEXT_CHARS || text.trim().isEmpty()
		    || text.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) {
			throw new BadRequestException();
		}
	}

	/**
	 * 限制单页最大记录数，避免查询一次加载无界的消息内容。
	 *
	 * @param limit 请求的每页记录数
	 * @throws BadRequestException 数量不在 1 至 100 之间
	 */
	static void checkLimit(long limit) throws BadRequestException {
		if (limit < 1 || limit > MAX_PAGE_SIZE) {
			throw new BadRequestException();
		}
	}

	/**
	 * 校验会话类型。当前协议仅支持一对一会话，消息类型由专用接口决定。
	 *
	 * @param type 请求中的会话类型
	 * @throws BadRequestException 类型为空或不等于 1
	 */
	static void checkType(Integer type) throws BadRequestException {
		if (!Integer.valueOf(TALK_TYPE).equals(type)) {
			throw new BadRequestException();
		}
	}
}
