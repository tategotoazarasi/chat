package com.example.chat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 真实网络 WebSocket 测试客户端，支持自定义请求头、观察关闭事件和读取 JSON 事件。
 */
final class LoopbackWebSocketClient extends WebSocketListener implements AutoCloseable {
	private final BlockingQueue<JsonObject> messages      = new LinkedBlockingQueue<>();
	private final CountDownLatch            openLatch     = new CountDownLatch(1);
	private final CountDownLatch            terminalLatch = new CountDownLatch(1);
	private final AtomicBoolean             opened        = new AtomicBoolean(false);
	private final AtomicBoolean             terminal      = new AtomicBoolean(false);
	private final AtomicReference<Throwable> failure      = new AtomicReference<>();
	private final AtomicReference<String>   protocolError = new AtomicReference<>();
	private final AtomicInteger             closeCode     = new AtomicInteger(-1);
	private final AtomicReference<String>   closeReason   = new AtomicReference<>();
	private volatile WebSocket              webSocket;

	private LoopbackWebSocketClient(OkHttpClient client, String url, String... headerPairs) {
		if (headerPairs.length % 2 != 0) {
			throw new IllegalArgumentException("Header pairs must contain a name and a value");
		}
		Request.Builder builder = new Request.Builder().url(url);
		for (int i = 0; i < headerPairs.length; i += 2) {
			builder.addHeader(headerPairs[i], headerPairs[i + 1]);
		}
		webSocket = client.newWebSocket(builder.build(), this);
	}

	/**
	 * 建立真实 WebSocket 连接。
	 *
	 * @param client      共享的测试客户端
	 * @param url         连接地址，仅限本地回环
	 * @param headerPairs 交替出现的请求头名称和值，可以重复添加同名请求头
	 * @return 客户端句柄
	 */
	static LoopbackWebSocketClient connect(OkHttpClient client, String url, String... headerPairs) {
		return new LoopbackWebSocketClient(client, url, headerPairs);
	}

	/**
	 * 等待连接打开。
	 *
	 * @param timeout 超时时间
	 * @param unit    时间单位
	 * @return 连接已打开返回 true；提前失败或超时返回 false
	 * @throws InterruptedException 当前线程被中断
	 */
	boolean awaitOpen(long timeout, TimeUnit unit) throws InterruptedException {
		long deadline = System.nanoTime() + unit.toNanos(timeout);
		while (System.nanoTime() < deadline) {
			if (opened.get()) {
				return true;
			}
			if (terminal.get()) {
				return false;
			}
			if (openLatch.await(10, TimeUnit.MILLISECONDS)) {
				return opened.get();
			}
		}
		return false;
	}

	/**
	 * 等待连接结束，包括服务端关闭、客户端关闭和握手失败。
	 *
	 * @param timeout 超时时间
	 * @param unit    时间单位
	 * @return 在超时前结束返回 true
	 * @throws InterruptedException 当前线程被中断
	 */
	boolean awaitTerminal(long timeout, TimeUnit unit) throws InterruptedException {
		return terminalLatch.await(timeout, unit);
	}

	/**
	 * 发送文本帧。
	 *
	 * @param text 文本内容
	 * @return 发送任务是否成功入队
	 */
	boolean send(String text) {
		return webSocket != null && webSocket.send(text);
	}

	/**
	 * 发送标准心跳请求。
	 *
	 * @return 发送任务是否成功入队
	 */
	boolean heartbeat() {
		return send("{\"event\":\"heartbeat\"}");
	}

	/**
	 * 等待下一条 JSON 事件。
	 *
	 * @return 事件对象
	 * @throws InterruptedException 当前线程被中断
	 */
	JsonObject nextEvent() throws InterruptedException {
		JsonObject message = messages.poll(5, TimeUnit.SECONDS);
		if (message == null) {
			throw new AssertionError("Timed out waiting for WebSocket event; failure=" + failure.get() +
			                         ", protocolError=" + protocolError.get());
		}
		return message;
	}

	/**
	 * 在指定时间内尝试读取下一条事件。
	 *
	 * @param timeout 超时时间
	 * @param unit    时间单位
	 * @return 事件或 null
	 * @throws InterruptedException 当前线程被中断
	 */
	JsonObject poll(long timeout, TimeUnit unit) throws InterruptedException {
		return messages.poll(timeout, unit);
	}

	/**
	 * @return 当前连接是否处于打开状态
	 */
	boolean isOpen() {
		return opened.get() && !terminal.get();
	}

	/**
	 * @return 是否观察到连接结束
	 */
	boolean isTerminal() {
		return terminal.get();
	}

	/**
	 * @return 最近一次服务端关闭状态码；未知时为 -1
	 */
	int closeCode() {
		return closeCode.get();
	}

	/**
	 * @return 最近一次服务端关闭原因
	 */
	String closeReason() {
		return closeReason.get();
	}

	/**
	 * @return 接收服务端消息时发现的协议错误；没有错误返回 null
	 */
	String protocolError() {
		return protocolError.get();
	}

	@Override
	public void onOpen(WebSocket webSocket, Response response) {
		opened.set(true);
		openLatch.countDown();
	}

	@Override
	public void onMessage(WebSocket webSocket, String text) {
		try {
			JsonElement element = JsonParser.parseString(text);
			if (!element.isJsonObject()) {
				protocolError.set("Server message is not a JSON object: " + text);
				return;
			}
			messages.add(element.getAsJsonObject());
		} catch (RuntimeException e) {
			protocolError.set("Server message is not valid JSON: " + text);
		}
	}

	@Override
	public void onClosing(WebSocket webSocket, int code, String reason) {
		closeCode.set(code);
		closeReason.set(reason);
		opened.set(false);
		terminal.set(true);
		terminalLatch.countDown();
		try {
			webSocket.close(1000, null);
		} catch (RuntimeException ignored) {
		}
	}

	@Override
	public void onClosed(WebSocket webSocket, int code, String reason) {
		if (closeCode.get() == -1) {
			closeCode.set(code);
			closeReason.set(reason);
		}
		opened.set(false);
		terminal.set(true);
		terminalLatch.countDown();
	}

	@Override
	public void onFailure(WebSocket webSocket, Throwable t, Response response) {
		failure.compareAndSet(null, t);
		opened.set(false);
		terminal.set(true);
		terminalLatch.countDown();
	}

	@Override
	public void close() {
		if (!terminal.get() && webSocket != null) {
			try {
				webSocket.close(1000, "test");
				if (!terminalLatch.await(2, TimeUnit.SECONDS)) {
					webSocket.cancel();
					terminalLatch.await(1, TimeUnit.SECONDS);
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				webSocket.cancel();
			} catch (RuntimeException e) {
				webSocket.cancel();
			}
		}
	}
}
