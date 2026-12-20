package com.example.chat;

import com.google.gson.JsonParser;
import com.example.chat.exceptions.BadGatewayException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.GsonHttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 自动校验 docs/openapi.yaml 本身，并将 MockMvc 实际响应与 OpenAPI 契约逐项比对。
 */
class OpenApiContractTests {
	private final ChatRecordRepository records  = mock(ChatRecordRepository.class);
	private final ImageUploader        uploader = mock(ImageUploader.class);
	private final ChatService          service  = new ChatService(records, new MessageStore(records),
	                                                              uploader, new TestAuthenticator());
	private final MockMvc              http     = MockMvcBuilders.standaloneSetup(new ChatRecordController(service))
	                                                            .setMessageConverters(new GsonHttpMessageConverter())
	                                                            .build();

	@Test
	void openApiDocumentExamplesAndReferencesAreValidTest() {
		OpenApiContract.validateSpec();
	}

	@Test
	void httpResponsesMatchOpenApiContractTest() throws Exception {
		when(uploader.upload(eq("c1"), any(byte[].class))).thenReturn("/image.png");
		when(records.save(any(ChatRecord.class))).thenAnswer(invocation -> {
			ChatRecord record = invocation.getArgument(0);
			record.setId(9);
			return record;
		});
		when(records.addTalkList("1", "2")).thenReturn(1);
		ChatRecord row = new ChatRecord(11, "1", "2", 0L, "hello", ChatRecord.TYP_TEXT, false, true);
		when(records.getTalkRank("1", false, 10)).thenReturn(Collections.singletonList(row));
		when(records.getLatestTalkRecords("1", "2", 10L)).thenReturn(Collections.singletonList(row));

		assertContract(post("/talk/message/text").header("accessToken", "c1")
		                                         .contentType(MediaType.APPLICATION_JSON)
		                                         .content("{\"receiver_id\":\"2\",\"talk_type\":1,\"text\":\"hello\"}"),
		               "POST", "/talk/message/text", 200);
		assertContract(post("/talk/message/text").header("accessToken", "c1")
		                                         .contentType(MediaType.APPLICATION_JSON)
		                                         .content("{}"),
		               "POST", "/talk/message/text", 400);
		assertContract(get("/talk/list/10"), "GET", "/talk/list/10", 400);
		assertContract(get("/talk/list/10").header("accessToken", "invalid"), "GET", "/talk/list/10", 403);
		assertContract(get("/talk/list/10").header("accessToken", "c1"), "GET", "/talk/list/10", 200);
		assertContract(get("/talk/records/0/2/1/10").header("accessToken", "c1"),
		               "GET", "/talk/records/0/2/1/10", 200);
		assertContract(multipart("/talk/message/image")
				               .file(new MockMultipartFile("image", "a.png", "image/png", new byte[]{1, 2}))
				               .param("talk_type", "1").param("receiver_id", "2")
				               .header("accessToken", "c1"),
		               "POST", "/talk/message/image", 200);
		assertContract(multipart("/talk/message/image")
				               .param("talk_type", "1").param("receiver_id", "2")
				               .header("accessToken", "c1"),
		               "POST", "/talk/message/image", 400);
		assertContract(post("/talk/delete").header("accessToken", "c1")
		                                   .contentType(MediaType.APPLICATION_JSON)
		                                   .content("{\"list_id\":\"12\"}"),
		               "POST", "/talk/delete", 200);

		ImageUploader failure = mock(ImageUploader.class);
		when(failure.upload(any(String.class), any(byte[].class))).thenThrow(new BadGatewayException());
		ChatService chat = new ChatService(records, new MessageStore(records), failure, new TestAuthenticator());
		MockMvc failing = MockMvcBuilders.standaloneSetup(new ChatRecordController(chat))
		                                 .setMessageConverters(new GsonHttpMessageConverter())
		                                 .build();
		MvcResult result = failing.perform(multipart("/talk/message/image").file("image", new byte[]{1})
		                                                                     .param("talk_type", "1")
		                                                                     .param("receiver_id", "2")
		                                                                     .header("accessToken", "c1"))
		                          .andReturn();
		assertEquals(502, result.getResponse().getStatus());
		OpenApiContract.validateHttpResponse("POST", "/talk/message/image", 502,
		                                     result.getResponse().getContentAsString());
	}

	@Test
	void contractValidatorRejectsMismatchedPayloadsTest() {
		assertThrows(AssertionError.class, () -> OpenApiContract.validateHttpResponse(
				"GET", "/talk/list/10", 200, "{\"code\":200}"));
		assertThrows(AssertionError.class, () -> OpenApiContract.validateHttpResponse(
				"GET", "/talk/list/10", 418, "{\"code\":200,\"data\":[]}"));
		assertThrows(AssertionError.class, () -> OpenApiContract.validateWebSocketServerEvent(
				JsonParser.parseString("{\"event\":\"unknown\"}").getAsJsonObject()));
	}

	private void assertContract(MockHttpServletRequestBuilder request, String method, String path, int status)
			throws Exception {
		MvcResult result = http.perform(request).andReturn();
		assertEquals(status, result.getResponse().getStatus());
		String contentType = result.getResponse().getContentType();
		assertNotNull(contentType);
		assertTrue(contentType.startsWith(MediaType.APPLICATION_JSON_VALUE), "content type: " + contentType);
		OpenApiContract.validateHttpResponse(method, path, status, result.getResponse().getContentAsString());
	}
}
