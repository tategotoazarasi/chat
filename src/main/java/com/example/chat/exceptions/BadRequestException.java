package com.example.chat.exceptions;

/**
 * 请求参数不符合会话协议。
 *
 * <p>对外统一映射为 HTTP 400，不返回请求正文或内部校验细节。</p>
 */
public class BadRequestException extends Exception {
	/**
	 * 序列化版本号。
	 */
	private static final long serialVersionUID = 1L;
}
