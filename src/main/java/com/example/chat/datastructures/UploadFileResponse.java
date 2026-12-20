package com.example.chat.datastructures;

/**
 * 文件上传响应。
 *
 * <p>对应外部上传服务返回的 JSON；只有 {@code success} 为 true 且 {@code url} 非空时才视为上传成功。</p>
 */
public class UploadFileResponse {
	/**
	 * 业务是否成功。
	 */
	private boolean success;
	/**
	 * 文件服务说明信息。
	 */
	private String  message;
	/**
	 * 文件服务状态码。
	 */
	private int     code;
	/**
	 * 上传后的文件访问地址。
	 */
	private String  url;

	/**
	 * 查询业务是否成功。
	 *
	 * @return 成功返回 true
	 */
	public boolean isSuccess() {
		return success;
	}

	/**
	 * 设置业务是否成功。
	 *
	 * @param success 是否成功
	 */
	public void setSuccess(boolean success) {
		this.success = success;
	}

	/**
	 * 获取文件服务说明信息。
	 *
	 * @return 说明信息
	 */
	public String getMessage() {
		return message;
	}

	/**
	 * 设置文件服务说明信息。
	 *
	 * @param message 说明信息
	 */
	public void setMessage(String message) {
		this.message = message;
	}

	/**
	 * 获取文件服务状态码。
	 *
	 * @return 状态码
	 */
	public int getCode() {
		return code;
	}

	/**
	 * 设置文件服务状态码。
	 *
	 * @param code 状态码
	 */
	public void setCode(int code) {
		this.code = code;
	}

	/**
	 * 获取文件访问地址。
	 *
	 * @return 文件访问地址
	 */
	public String getUrl() {
		return url;
	}

	/**
	 * 设置文件访问地址。
	 *
	 * @param url 文件访问地址
	 */
	public void setUrl(String url) {
		this.url = url;
	}
}
