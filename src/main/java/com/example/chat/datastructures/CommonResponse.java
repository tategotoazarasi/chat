package com.example.chat.datastructures;

import org.springframework.http.HttpStatus;

/**
 * 不可变的通用响应。
 *
 * <p>仅包含公开的 HTTP 状态码与原因短语，不返回内部异常、堆栈或请求内容。
 * 四个预定义实例可直接复用，避免在异常处理路径上重复创建对象。</p>
 */
public final class CommonResponse {
	/**
	 * 403 无权限响应。
	 */
	public static final CommonResponse FORBIDDEN   = new CommonResponse(HttpStatus.FORBIDDEN);
	/**
	 * 200 成功响应。
	 */
	public static final CommonResponse OK          = new CommonResponse(HttpStatus.OK);
	/**
	 * 400 请求错误响应。
	 */
	public static final CommonResponse BAD_REQUEST = new CommonResponse(HttpStatus.BAD_REQUEST);
	/**
	 * 502 上传服务错误响应。
	 */
	public static final CommonResponse BAD_GATEWAY = new CommonResponse(HttpStatus.BAD_GATEWAY);

	/**
	 * HTTP 状态码。
	 */
	private final int    code;
	/**
	 * HTTP 状态原因短语。
	 */
	private final String message;

	/**
	 * 根据 HTTP 状态生成响应。
	 *
	 * @param status HTTP 状态
	 */
	private CommonResponse(HttpStatus status) {
		this.code    = status.value();
		this.message = status.getReasonPhrase();
	}

	/**
	 * 获取 HTTP 状态码。
	 *
	 * @return 状态码，例如 200 或 400
	 */
	public int getCode() {
		return code;
	}

	/**
	 * 获取 HTTP 状态原因短语。
	 *
	 * @return 原因短语，例如 {@code OK}
	 */
	public String getMessage() {
		return message;
	}
}
