package com.example.chat;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 仅监听本地回环地址的 HTTPS 图片上传服务，用于验证 {@link ImageUploader} 的真实网络调用。
 */
final class LoopbackUploadServer implements AutoCloseable {
	private static final Gson                   GSON = new Gson();
	private final        HttpsServer            server;
	private final        ExecutorService        executor;
	private final        AtomicInteger          requestCount = new AtomicInteger();
	private final        AtomicReference<String> lastToken   = new AtomicReference<>();
	private final        AtomicReference<byte[]> lastImage   = new AtomicReference<>();
	private final        AtomicReference<Integer> lastFileType = new AtomicReference<>();
	private volatile     boolean                failed;

	/**
	 * 在 127.0.0.1 的随机端口启动 HTTPS 上传服务。
	 *
	 * @return 已启动的服务
	 */
	static LoopbackUploadServer start() {
		try {
			HttpsServer server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			server.setHttpsConfigurator(new HttpsConfigurator(TlsTestSupport.serverSslContext()));
			ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
				Thread thread = new Thread(runnable, "loopback-upload-server");
				thread.setDaemon(true);
				return thread;
			});
			server.setExecutor(executor);
			LoopbackUploadServer instance = new LoopbackUploadServer(server, executor);
			server.createContext("/upload", instance::handle);
			server.start();
			return instance;
		} catch (IOException e) {
			throw new IllegalStateException("Cannot start loopback upload server", e);
		}
	}

	private LoopbackUploadServer(HttpsServer server, ExecutorService executor) {
		this.server   = server;
		this.executor = executor;
	}

	/**
	 * 返回上传接口 URL。
	 *
	 * @return HTTPS 上传地址
	 */
	String url() {
		return "https://127.0.0.1:" + server.getAddress().getPort() + "/upload";
	}

	/**
	 * 清空上一个测试记录的请求信息。
	 */
	void reset() {
		requestCount.set(0);
		lastToken.set(null);
		lastImage.set(null);
		lastFileType.set(null);
		failed = false;
	}

	/**
	 * @return 已接收并成功响应的上传请求数
	 */
	int requestCount() {
		return requestCount.get();
	}

	/**
	 * @return 最近一次请求携带的访问令牌
	 */
	String lastToken() {
		return lastToken.get();
	}

	/**
	 * @return 最近一次请求解码后的图片字节
	 */
	byte[] lastImage() {
		byte[] image = lastImage.get();
		return image == null ? null : image.clone();
	}

	/**
	 * @return 最近一次请求携带的文件类型
	 */
	Integer lastFileType() {
		return lastFileType.get();
	}

	/**
	 * @return 处理请求时是否发生了未预期异常
	 */
	boolean failed() {
		return failed;
	}

	@Override
	public void close() {
		server.stop(0);
		executor.shutdownNow();
	}

	private void handle(HttpExchange exchange) throws IOException {
		try {
			exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
			if (!"POST".equals(exchange.getRequestMethod())) {
				respond(exchange, 405, "{\"success\":false,\"message\":\"Method Not Allowed\"}");
				return;
			}
			byte[] body = readAll(exchange.getRequestBody());
			UploadPayload payload = GSON.fromJson(new String(body, StandardCharsets.UTF_8),
			                                     UploadPayload.class);
			if (payload == null || payload.accessToken == null || payload.base64 == null ||
			    payload.file == null || payload.file != 0) {
				respond(exchange, 400, "{\"success\":false,\"message\":\"Invalid payload\"}");
				return;
			}
			byte[] image = Base64.getDecoder().decode(payload.base64);
			lastToken.set(payload.accessToken);
			lastImage.set(image);
			lastFileType.set(payload.file);
			requestCount.incrementAndGet();
			respond(exchange, 200,
			        "{\"success\":true,\"message\":\"OK\",\"code\":200,\"url\":\"/images/uploaded.png\"}");
		} catch (IllegalArgumentException | JsonParseException e) {
			respond(exchange, 400, "{\"success\":false,\"message\":\"Invalid payload\"}");
		} catch (IOException e) {
			failed = true;
		} finally {
			exchange.close();
		}
	}

	private static void respond(HttpExchange exchange, int status, String json) throws IOException {
		byte[] response = json.getBytes(StandardCharsets.UTF_8);
		exchange.sendResponseHeaders(status, response.length);
		try (OutputStream output = exchange.getResponseBody()) {
			output.write(response);
		}
	}

	private static byte[] readAll(InputStream input) throws IOException {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		byte[] buffer = new byte[4096];
		int read;
		while ((read = input.read(buffer)) != -1) {
			output.write(buffer, 0, read);
		}
		return output.toByteArray();
	}

	private static final class UploadPayload {
		private Integer file;
		private String  base64;
		private String  accessToken;
	}
}
