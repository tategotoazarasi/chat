package com.example.chat;

import java.util.Objects;

/**
 * 不可变用户身份。
 *
 * <p>身份由登录角色与用户 ID 共同确定：同一个 ID 可以分别登录买家和商家角色，
 * 两者在在线连接表、会话方向和消息发送者判断中互不覆盖。</p>
 */
public final class UserInfo {
	/**
	 * 是否为商家角色；false 表示买家。
	 */
	private final boolean isShop;
	/**
	 * 用户 ID 或商家 ID。
	 */
	private final String  uid;

	/**
	 * 创建用户身份。
	 *
	 * @param isShop 是否为商家角色
	 * @param uid    用户 ID 或商家 ID，不能为 null
	 * @throws NullPointerException uid 为 null
	 */
	public UserInfo(boolean isShop, String uid) {
		this.isShop = isShop;
		this.uid    = Objects.requireNonNull(uid, "uid");
	}

	/**
	 * 查询是否为商家角色。
	 *
	 * @return 商家返回 true，买家返回 false
	 */
	public boolean isShop() {
		return isShop;
	}

	/**
	 * 获取用户 ID。
	 *
	 * @return 用户 ID 或商家 ID
	 */
	public String getUid() {
		return uid;
	}

	/**
	 * 按角色和 ID 比较身份。
	 *
	 * @param o 待比较对象
	 * @return 对象为 UserInfo 且角色与 ID 均相同时返回 true
	 */
	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof UserInfo)) {
			return false;
		}

		UserInfo userInfo = (UserInfo) o;

		if (isShop() != userInfo.isShop()) {
			return false;
		}
		return getUid().equals(userInfo.getUid());
	}

	/**
	 * 计算与角色和 ID 一致的哈希值。
	 *
	 * @return 身份哈希值
	 */
	@Override
	public int hashCode() {
		int result = (isShop() ? 1 : 0);
		result = 31 * result + getUid().hashCode();
		return result;
	}
}
