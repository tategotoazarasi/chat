package com.example.chat;

import com.example.chat.exceptions.ForbiddenException;

/**
 * 仅在测试类路径允许动态生成参与者，避免测试接触真实凭据。
 */
final class TestAuthenticator implements UserAuthenticator {
	@Override
	public UserInfo authenticate(String token) throws ForbiddenException {
		if (token == null || !token.matches("[cs][a-z0-9_-]{1,20}")) {
			throw new ForbiddenException();
		}
		return new UserInfo(token.startsWith("s"), token.substring(1));
	}
}
