package com.example.chat;

import com.example.chat.exceptions.BadGatewayException;
import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 通过 OkHttp 调用边界模拟上传服务，测试不向外部发送凭据或图片。
 */
class ImageUploaderTests {
	private final Call          call     = mock(Call.class);
	private final ImageUploader uploader = new ImageUploader("https://upload.example.invalid/", request -> call);

	private Response response(int code, String text) {
		return new Response.Builder().request(new Request.Builder().url("https://upload.example.invalid/").build())
		                             .protocol(Protocol.HTTP_1_1).code(code).message("test")
		                             .body(ResponseBody.create(text, MediaType.get("application/json"))).build();
	}

	@Test
	void successfulUploadTest() throws Exception {
		when(call.execute()).thenReturn(response(200, "{\"success\":true,\"url\":\"/image\"}"));
		assertEquals("/image", uploader.upload("test", new byte[]{1}));
	}

	@Test
	void responseSizeBoundaryTest() throws Exception {
		String padding = String.join("", Collections.nCopies(65536 - "{\"success\":true,\"url\":\"/x\"}".length(), " "));
		when(call.execute()).thenReturn(response(200, "{\"success\":true,\"url\":\"/x\"}" + padding));
		assertEquals("/x", uploader.upload("test", new byte[]{1}));

		when(call.execute()).thenReturn(response(200, "{\"success\":true,\"url\":\"/x\"}" + padding + " "));
		assertThrows(BadGatewayException.class, () -> uploader.upload("test", new byte[]{1}));
	}

	@Test
	void missingBodyTest() throws Exception {
		Response empty = new Response.Builder().request(new Request.Builder().url("https://upload.example.invalid/").build())
				.protocol(Protocol.HTTP_1_1).code(200).message("test").build();
		when(call.execute()).thenReturn(empty);
		assertThrows(BadGatewayException.class, () -> uploader.upload("test", new byte[]{1}));
	}

	@Test
	void invalidResponseTest() throws Exception {
		for (String body : new String[]{"null", "{", "{}", "{\"success\":true}", "{\"success\":true,\"url\":\" \"}",
		                                String.join("", Collections.nCopies(65537, "x")),
		                                "{\"success\":true,\"url\":\"" +
		                                String.join("", Collections.nCopies(2049, "x")) + "\"}"}) {
			when(call.execute()).thenReturn(response(200, body));
			assertThrows(BadGatewayException.class, () -> uploader.upload("test", new byte[]{1}));
		}
		when(call.execute()).thenReturn(response(503, "{}"));
		assertThrows(BadGatewayException.class, () -> uploader.upload("test", new byte[]{1}));
		when(call.execute()).thenThrow(new IOException());
		assertThrows(BadGatewayException.class, () -> uploader.upload("test", new byte[]{1}));
	}

	@Test
	void invalidEndpointTest() {
		for (String url : new String[]{"", "http://upload.example.invalid/",
		                               "https://user@upload.example.invalid/",
		                               "https://:pass@upload.example.invalid/"}) {
			assertThrows(BadGatewayException.class, () -> new ImageUploader(url).upload("test", new byte[]{1}));
		}
		ImageUploader valid = new ImageUploader("https://upload.example.invalid/", request -> call);
		assertThrows(BadGatewayException.class, () -> valid.upload(null, new byte[]{1}));
		assertThrows(BadGatewayException.class, () -> valid.upload("test", null));
	}
}
