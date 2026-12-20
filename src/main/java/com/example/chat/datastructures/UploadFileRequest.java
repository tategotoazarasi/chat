package com.example.chat.datastructures;

/**
 * 文件上传请求。
 *
 * <p>提交给受信任上传服务的 JSON 负载，包含文件类型、Base64 图片数据和原始访问令牌。</p>
 */
public class UploadFileRequest {
	/**
	 * 文件类型。
	 */
	private int    file;
	/**
	 * 图片数据的 Base64 编码。
	 */
	private String base64;
	/**
	 * 用户访问令牌。
	 */
	private String accessToken;

	/**
	 * 创建文件上传请求。
	 *
	 * @param file        文件类型
	 * @param base64      图片数据的 Base64 编码
	 * @param accessToken 用户访问令牌
	 */
	public UploadFileRequest(int file, String base64, String accessToken) {
		this.file        = file;
		this.base64      = base64;
		this.accessToken = accessToken;
	}

	/**
	 * 获取文件类型。
	 *
	 * @return 文件类型
	 */
	public int getFile() {
		return file;
	}

	/**
	 * 设置文件类型。
	 *
	 * @param file 文件类型
	 */
	public void setFile(int file) {
		this.file = file;
	}

	/**
	 * 获取图片 Base64 数据。
	 *
	 * @return 图片 Base64 数据
	 */
	public String getBase64() {
		return base64;
	}

	/**
	 * 设置图片 Base64 数据。
	 *
	 * @param base64 图片 Base64 数据
	 */
	public void setBase64(String base64) {
		this.base64 = base64;
	}

	/**
	 * 获取访问令牌。
	 *
	 * @return 访问令牌
	 */
	public String getAccessToken() {
		return accessToken;
	}

	/**
	 * 设置访问令牌。
	 *
	 * @param accessToken 访问令牌
	 */
	public void setAccessToken(String accessToken) {
		this.accessToken = accessToken;
	}
}
