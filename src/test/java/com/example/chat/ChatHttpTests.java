package com.example.chat;

import com.example.chat.datastructures.ChatRecordData;
import com.example.chat.datastructures.CommonResponse;
import com.example.chat.datastructures.TalkListData;
import com.example.chat.datastructures.TalkListResponse;
import com.example.chat.datastructures.TalkRecordsResponse;
import com.example.chat.exceptions.BadGatewayException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.GsonHttpMessageConverter;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 按外部 HTTP 协议断言状态码和响应结构，覆盖正常路径与全部错误映射。
 */
class ChatHttpTests {
	private final ChatRecordRepository records  = mock(ChatRecordRepository.class);
	private final ImageUploader        uploader = mock(ImageUploader.class);
	private final ChatService          service  = new ChatService(records, new MessageStore(records),
	                                                              uploader, new TestAuthenticator());
	private final MockMvc              http     = MockMvcBuilders.standaloneSetup(new ChatRecordController(service))
	                                                            .setMessageConverters(new GsonHttpMessageConverter())
	                                                            .build();

	@Test
	void invalidRequestsTest() throws Exception {
		http.perform(get("/talk/list/1")).andExpect(status().isBadRequest());
		http.perform(get("/talk/list/1").header("accessToken", "invalid"))
		    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(403));
		for (String limit : new String[]{"0", "-1", "101", "invalid"}) {
			http.perform(get("/talk/list/" + limit).header("accessToken", "c1"))
			    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
		}
		for (String body : new String[]{"{", "{}", "null", "{\"receiver_id\":\"2\",\"text\":\"private\"}"}) {
			http.perform(post("/talk/message/text").header("accessToken", "c1")
			                                       .contentType(MediaType.APPLICATION_JSON).content(body))
			    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Bad Request"));
		}
		verifyNoInteractions(records, uploader);
	}

	@Test
	void missingMultipartParametersTest() throws Exception {
		http.perform(multipart("/talk/message/image")
				             .file(new MockMultipartFile("image", new byte[]{1}))
				             .param("talk_type", "1")
				             .header("accessToken", "c1"))
		    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
		http.perform(multipart("/talk/message/image")
				             .param("talk_type", "1")
				             .param("receiver_id", "2")
				             .header("accessToken", "c1"))
		    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
		verifyNoInteractions(records, uploader);
	}

	@Test
	void multipartSizeFailureMappingTest() {
		MockHttpServletResponse response = new MockHttpServletResponse();
		CommonResponse body = new ChatRecordController(service).handleBadRequestException(
				new MaxUploadSizeExceededException(1024), response);
		assertEquals(400, response.getStatus());
		assertEquals(400, body.getCode());
	}

	@Test
	void validMessageAndHistoryTest() throws Exception {
		http.perform(post("/talk/message/text").header("accessToken", "c1")
		                                       .contentType(MediaType.APPLICATION_JSON)
		                                       .content("{\"receiver_id\":\"2\",\"talk_type\":1,\"text\":\"hello\"}"))
		    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200));
		http.perform(get("/talk/records/0/2/1/10").header("accessToken", "c1"))
		    .andExpect(status().isOk()).andExpect(jsonPath("$.data.rows").isEmpty());
		http.perform(post("/talk/delete").header("accessToken", "c1")
		                                 .contentType(MediaType.APPLICATION_JSON).content("{\"list_id\":\"12\"}"))
		    .andExpect(status().isOk());
	}

	@Test
	void validImageMessageTest() throws Exception {
		when(uploader.upload(eq("c1"), any(byte[].class))).thenReturn("/image.png");
		when(records.save(any(ChatRecord.class))).thenAnswer(invocation -> {
			ChatRecord record = invocation.getArgument(0);
			record.setId(9);
			return record;
		});
		when(records.addTalkList("1", "2")).thenReturn(1);
		http.perform(multipart("/talk/message/image")
				             .file(new MockMultipartFile("image", "a.png", "image/png", new byte[]{1, 2}))
				             .param("talk_type", "1").param("receiver_id", "2")
				             .header("accessToken", "c1"))
		    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200));
		verify(records).save(argThat(record -> record.getType() == ChatRecord.TYP_IMG
		                                      && "/image.png".equals(record.getContent())));
	}

	@Test
	void validListAndRecordsResponsesTest() throws Exception {
		ChatRecord row = new ChatRecord(11, "1", "2", 0L, "hello", ChatRecord.TYP_TEXT, false, true);
		when(records.getTalkRank("1", false, 10)).thenReturn(Collections.singletonList(row));
		when(records.getLatestTalkRecords("1", "2", 10L)).thenReturn(Collections.singletonList(row));
		http.perform(get("/talk/list/10").header("accessToken", "c1"))
		    .andExpect(status().isOk())
		    .andExpect(jsonPath("$.code").value(200))
		    .andExpect(jsonPath("$.data[0].receiver_id").value("2"));
		http.perform(get("/talk/records/0/2/1/10").header("accessToken", "c1"))
		    .andExpect(status().isOk())
		    .andExpect(jsonPath("$.message").value("OK"))
		    .andExpect(jsonPath("$.data.record_id").value(11))
		    .andExpect(jsonPath("$.data.rows[0].content").value("hello"));
		TalkListResponse list = service.getTalkList(10, "c1");
		TalkListData expected = list.getData().get(0);
		assertEquals("2", expected.getReceiverId());
		TalkRecordsResponse recordsResponse = service.getTalkRecords(0, "2", 1, 10L, "c1");
		ChatRecordData expectedData = recordsResponse.getData().getRows().get(0);
		assertEquals("hello", expectedData.getContent());
	}

	@Test
	void gatewayFailureTest() throws Exception {
		ImageUploader failure = mock(ImageUploader.class);
		when(failure.upload(anyString(), any())).thenThrow(new BadGatewayException());
		ChatService chat = new ChatService(records, new MessageStore(records), failure, new TestAuthenticator());
		MockMvcBuilders.standaloneSetup(new ChatRecordController(chat)).build()
		               .perform(multipart("/talk/message/image").file("image", new byte[]{1})
		                                                        .param("talk_type", "1").param("receiver_id", "2")
		                                                        .header("accessToken", "c1"))
		               .andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value(502));
	}
}
