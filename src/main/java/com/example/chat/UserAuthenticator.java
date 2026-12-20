package com.example.chat;

import com.example.chat.exceptions.ForbiddenException;

/**
 * 用户认证器接口。
 *
 * <p>HTTP 与 WebSocket 入口共用该抽象：实现类根据访问令牌返回不可变的用户身份，
 * 无法识别或已撤销的令牌统一抛出 {@link ForbiddenException}。</p>
 */
public interface UserAuthenticator {
	/**
	 * 认证访问令牌。
	 *
	 * @param accessToken 客户端在请求头或握手头中提交的访问令牌
	 * @return 通过认证的用户信息
	 * @throws ForbiddenException 令牌无效、缺失或已不可用
	 */
	UserInfo authenticate(String accessToken) throws ForbiddenException;
}
