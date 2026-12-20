package com.example.chat;

import com.example.chat.exceptions.ForbiddenException;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 小规模部署使用的静态令牌认证器。
 *
 * <p>启动时解析一次配置，之后保持只读，HTTP 与 WebSocket 共享同一份实例。
 * 未配置任何令牌时拒绝全部访问；接入统一身份服务时可替换 {@link UserAuthenticator} 实现。</p>
 */
public final class MyUserAuthenticator implements UserAuthenticator {
	/**
	 * 客户端令牌格式：32 至 128 位字母、数字、下划线或连字符。
	 */
	private static final Pattern               TOKEN = Pattern.compile("[A-Za-z0-9_-]{32,128}");
	/**
	 * 令牌到用户身份的只读映射。
	 */
	private final        Map<String, UserInfo> users;

	/**
	 * 解析逗号分隔的“令牌=角色前缀与用户 ID”配置。
	 *
	 * <p>前缀 {@code c} 表示买家，{@code s} 表示商家。配置为空或 null 时构造空映射；
	 * 任一条目格式错误、令牌重复或 ID 不合规都会抛出异常，且错误信息不包含配置原文。</p>
	 *
	 * @param entries 服务端提供的令牌映射
	 * @throws IllegalArgumentException 配置格式错误、令牌重复或身份 ID 无效
	 */
	public MyUserAuthenticator(String entries) {
		Map<String, UserInfo> parsed = new HashMap<>();
		if (entries != null && !entries.isEmpty()) {
			for (String entry : entries.split(",", -1)) {
				String[] pair = entry.split("=", -1);
				if (pair.length != 2) {
					throw invalidConfiguration();
				}
				String token    = pair[0];
				String identity = pair[1];
				if (!TOKEN.matcher(token).matches() || parsed.containsKey(token)
				    || !(identity.startsWith("c") || identity.startsWith("s"))
				    || !Conversation.validId(identity.substring(1))) {
					throw invalidConfiguration();
				}
				parsed.put(token, new UserInfo(identity.startsWith("s"), identity.substring(1)));
			}
		}
		this.users = Collections.unmodifiableMap(parsed);
	}

	/**
	 * 构造统一的配置错误异常，避免泄露令牌或 ID 片段。
	 *
	 * @return 不包含敏感配置内容的非法参数异常
	 */
	private static IllegalArgumentException invalidConfiguration() {
		return new IllegalArgumentException("Invalid CHAT_ACCESS_TOKENS configuration");
	}

	/**
	 * 查找并返回令牌对应的用户身份。
	 *
	 * @param accessToken 客户端提交的令牌
	 * @return 通过认证的用户信息
	 * @throws ForbiddenException 令牌为空、未配置或不存在
	 */
	@Override
	public UserInfo authenticate(String accessToken) throws ForbiddenException {
		UserInfo user = users.get(accessToken);
		if (user == null) {
			throw new ForbiddenException();
		}
		return user;
	}
}
