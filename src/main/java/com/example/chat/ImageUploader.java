package com.example.chat;

import com.example.chat.datastructures.UploadFileRequest;
import com.example.chat.datastructures.UploadFileResponse;
import com.example.chat.exceptions.BadGatewayException;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * 文件服务客户端。
 *
 * <p>令牌和图片只发送到配置的 HTTPS 端点，不跟随重定向、不自动重试，
 * 避免凭据被重定向到其他主机或重复上传。错误日志与响应中不暴露原图、令牌、
 * 上游响应正文或包含凭据的异常信息。</p>
 */
@Component
public class ImageUploader {
	/**
	 * 允许读取的上游响应体最大字节数，防止流式响应耗尽内存。
	 */
	private static final long      MAX_RESPONSE_BYTES = 65536;
	/**
	 * 上传接口请求体类型。
	 */
	private static final MediaType JSON               = MediaType.get("application/json; charset=utf-8");
	/**
	 * 允许调用的 HTTP 客户端抽象，便于测试注入模拟调用。
	 */
	private final        Call.Factory client;
	/**
	 * JSON 序列化与反序列化器。
	 */
	private final        Gson         gson             = new Gson();
	/**
	 * 解析后的上传服务地址，配置为空或非法时为 null。
	 */
	private final        HttpUrl      url;

	/**
	 * 使用 Spring 配置的上传服务地址创建客户端。
	 *
	 * <p>未配置上传服务时仍可使用文本接口，只有图片上传请求返回 502。</p>
	 *
	 * @param url 配置项 {@code chat.upload-url} 的值
	 */
	@Autowired
	public ImageUploader(@Value("${chat.upload-url}") String url) {
		this(url, new OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS)
		                                    .followRedirects(false).retryOnConnectionFailure(false).build());
	}

	/**
	 * 使用指定 HTTP 客户端创建上传器，供单元测试注入假响应。
	 *
	 * @param url    上传服务地址
	 * @param client HTTP 调用工厂
	 */
	ImageUploader(String url, Call.Factory client) {
		this.url    = HttpUrl.parse(url);
		this.client = client;
	}

	/**
	 * 上传图片并校验业务响应。
	 *
	 * <p>校验端点必须为不含内嵌凭据的 HTTPS 地址，限制响应体大小，包括没有
	 * {@code Content-Length} 的流式响应；上游非 2xx、JSON 无效、业务成功标记缺失
	 * 或返回地址为空/超长时统一抛出 {@link BadGatewayException}。</p>
	 *
	 * @param token 已认证的访问令牌
	 * @param data  经 multipart 大小限制的原始文件字节
	 * @return 上传服务返回的非空文件地址
	 * @throws BadGatewayException 上传地址缺失或不安全、传输失败、响应超限或业务失败
	 */
	public String upload(String token, byte[] data) throws BadGatewayException {
		if (url == null || !url.isHttps() || !url.username().isEmpty() || !url.password().isEmpty()
		    || token == null || data == null) {
			throw new BadGatewayException();
		}
		UploadFileRequest payload = new UploadFileRequest(0, Base64.getEncoder().encodeToString(data), token);
		Request request = new Request.Builder().url(url)
		                                       .post(RequestBody.create(gson.toJson(payload), JSON))
		                                       .build();
		try (Response response = client.newCall(request).execute()) {
			ResponseBody body = response.body();
			if (!response.isSuccessful() || body == null || body.source().request(MAX_RESPONSE_BYTES + 1)) {
				throw new BadGatewayException();
			}
			UploadFileResponse result = gson.fromJson(body.string(), UploadFileResponse.class);
			if (result == null || !result.isSuccess() || result.getUrl() == null || result.getUrl().trim().isEmpty()
			    || result.getUrl().length() > 2048) {
				throw new BadGatewayException();
			}
			return result.getUrl();
		} catch (IOException | JsonParseException e) {
			throw new BadGatewayException();
		}
	}
}
