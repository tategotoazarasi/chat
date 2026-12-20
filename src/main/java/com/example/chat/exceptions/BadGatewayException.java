package com.example.chat.exceptions;

/**
 * 上传服务不可用或返回无效业务结果。
 *
 * <p>对外统一映射为 HTTP 502，不携带上游响应正文或内部异常信息。</p>
 */
public class BadGatewayException extends Exception {
	/**
	 * 序列化版本号。
	 */
	private static final long serialVersionUID = 1L;
}
