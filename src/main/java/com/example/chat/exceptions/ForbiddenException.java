package com.example.chat.exceptions;

/**
 * 认证失败或会话不属于当前用户。
 *
 * <p>对外统一映射为 HTTP 403，不区分无效令牌与越权访问，避免泄露身份细节。</p>
 */
public class ForbiddenException extends Exception {
	/**
	 * 序列化版本号。
	 */
	private static final long serialVersionUID = 1L;
}
