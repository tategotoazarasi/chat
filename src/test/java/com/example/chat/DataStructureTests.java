package com.example.chat;

import com.example.chat.datastructures.ChatRecordData;
import com.example.chat.datastructures.CommonResponse;
import com.example.chat.datastructures.EventTalk;
import com.example.chat.datastructures.EventTalkList;
import com.example.chat.datastructures.HeartBeat;
import com.example.chat.datastructures.TalkDeleteRequest;
import com.example.chat.datastructures.TalkListData;
import com.example.chat.datastructures.TalkListResponse;
import com.example.chat.datastructures.TalkMessageTextRequest;
import com.example.chat.datastructures.TalkRecordsResponse;
import com.example.chat.datastructures.UploadFileRequest;
import com.example.chat.datastructures.UploadFileResponse;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 覆盖全部请求、响应数据结构及其 Gson 字段映射，防止协议字段名在重构中漂移。
 */
class DataStructureTests {
	private final Gson gson = new Gson();

	@Test
	void commonResponseTest() {
		assertEquals(200, CommonResponse.OK.getCode());
		assertEquals("OK", CommonResponse.OK.getMessage());
		assertEquals(400, CommonResponse.BAD_REQUEST.getCode());
		assertEquals("Bad Request", CommonResponse.BAD_REQUEST.getMessage());
		assertEquals(403, CommonResponse.FORBIDDEN.getCode());
		assertEquals("Forbidden", CommonResponse.FORBIDDEN.getMessage());
		assertEquals(502, CommonResponse.BAD_GATEWAY.getCode());
		assertEquals("Bad Gateway", CommonResponse.BAD_GATEWAY.getMessage());
	}

	@Test
	void chatRecordDataTest() {
		ChatRecordData.File file = new ChatRecordData.File("/first.png");
		assertEquals("/first.png", file.getUrl());
		file.setUrl("/second.png");
		assertEquals("/second.png", file.getUrl());

		ChatRecordData data = new ChatRecordData("a", file, "c", "time", 1, 2, "n", "r", 1, "u");
		assertEquals("a", data.getAvatar());
		assertSame(file, data.getFile());
		assertEquals("c", data.getContent());
		assertEquals("time", data.getCreatedAt());
		assertEquals(1, data.getId().intValue());
		assertEquals(2, data.getMsgType().intValue());
		assertEquals("n", data.getNickname());
		assertEquals("r", data.getReceiverId());
		assertEquals(1, data.getTalkType().intValue());
		assertEquals("u", data.getUserId());

		data.setAvatar("a2");
		data.setFile(new ChatRecordData.File("/third.png"));
		data.setContent("c2");
		data.setCreatedAt("time2");
		data.setId(2);
		data.setMsgType(1);
		data.setNickname("n2");
		data.setReceiverId("r2");
		data.setTalkType(1);
		data.setUserId("u2");

		assertEquals("a2", data.getAvatar());
		assertEquals("/third.png", data.getFile().getUrl());
		assertEquals("c2", data.getContent());
		assertEquals("time2", data.getCreatedAt());
		assertEquals(2, data.getId().intValue());
		assertEquals(1, data.getMsgType().intValue());
		assertEquals("n2", data.getNickname());
		assertEquals("r2", data.getReceiverId());
		assertEquals(1, data.getTalkType().intValue());
		assertEquals("u2", data.getUserId());

		JsonObject json = gson.toJsonTree(data).getAsJsonObject();
		assertEquals("time2", json.get("created_at").getAsString());
		assertEquals(1, json.get("msg_type").getAsInt());
		assertEquals("r2", json.get("receiver_id").getAsString());
		assertEquals(1, json.get("talk_type").getAsInt());
		assertEquals("u2", json.get("user_id").getAsString());
	}

	@Test
	void eventTalkTest() {
		ChatRecordData data = new ChatRecordData("", null, "hello", "time", 1, 1, "", "r", 1, "s");
		EventTalk.Content content = new EventTalk.Content(data, "r", "s", 1);
		assertSame(data, content.getData());
		assertEquals("r", content.getReceiverId());
		assertEquals("s", content.getSenderId());
		assertEquals(1, content.getTalkType().intValue());

		EventTalk.Content replacement = new EventTalk.Content(null, "r2", "s2", 1);
		content.setData(null);
		content.setReceiverId("r2");
		content.setSenderId("s2");
		content.setTalkType(1);
		assertNull(content.getData());
		assertEquals("r2", content.getReceiverId());
		assertEquals("s2", content.getSenderId());
		assertEquals(1, content.getTalkType().intValue());
		assertNotNull(replacement);

		EventTalk event = new EventTalk("event_talk", content);
		assertEquals("event_talk", event.getEvent());
		assertSame(content, event.getContent());
		EventTalk replacementEvent = new EventTalk("other", replacement);
		event.setEvent("other");
		event.setContent(replacement);
		assertEquals("other", event.getEvent());
		assertSame(replacement, event.getContent());
		assertNotNull(replacementEvent);

		JsonObject json = gson.toJsonTree(event).getAsJsonObject();
		JsonObject eventContent = json.getAsJsonObject("content");
		assertEquals("other", json.get("event").getAsString());
		assertEquals("r2", eventContent.get("receiver_id").getAsString());
		assertEquals("s2", eventContent.get("sender_id").getAsString());
		assertEquals(1, eventContent.get("talk_type").getAsInt());
	}

	@Test
	void eventTalkListTest() {
		TalkListData first = new TalkListData("a", "12", "hello", "n", "2", "time", 1);
		TalkListData second = new TalkListData("a", "13", "other", "n", "3", "time2", 1);
		EventTalkList event = new EventTalkList("event_talk_list", first);
		assertEquals("event_talk_list", event.getEvent());
		assertSame(first, event.getContent());
		EventTalkList replacement = new EventTalkList("other", second);
		event.setEvent("other");
		event.setContent(second);
		assertEquals("other", event.getEvent());
		assertSame(second, event.getContent());
		assertEquals("other", replacement.getEvent());
		assertSame(second, replacement.getContent());
	}

	@Test
	void heartBeatTest() {
		HeartBeat beat = new HeartBeat("heartbeat", "pong");
		assertEquals("heartbeat", beat.getEvent());
		assertEquals("pong", beat.getContent());
		beat.setEvent("event");
		beat.setContent("content");
		assertEquals("event", beat.getEvent());
		assertEquals("content", beat.getContent());
		assertEquals("event", gson.toJsonTree(beat).getAsJsonObject().get("event").getAsString());
	}

	@Test
	void talkDeleteRequestTest() {
		TalkDeleteRequest request = new TalkDeleteRequest("123");
		assertEquals("123", request.getListId());
		request.setListId("456");
		assertEquals("456", request.getListId());
		assertEquals("456", gson.toJsonTree(request).getAsJsonObject().get("list_id").getAsString());
	}

	@Test
	void talkListDataTest() {
		TalkListData data = new TalkListData("a", "12", "hello", "n", "2", "time", 1);
		assertEquals("a", data.getAvatar());
		assertEquals("12", data.getId());
		assertEquals("hello", data.getMsgText());
		assertEquals("n", data.getName());
		assertEquals("2", data.getReceiverId());
		assertEquals("time", data.getUpdatedAt());
		assertEquals(1, data.getTalkType().intValue());

		data.setAvatar("a2");
		data.setId("13");
		data.setMsgText("other");
		data.setName("n2");
		data.setReceiverId("3");
		data.setUpdatedAt("time2");
		data.setTalkType(1);
		assertEquals("a2", data.getAvatar());
		assertEquals("13", data.getId());
		assertEquals("other", data.getMsgText());
		assertEquals("n2", data.getName());
		assertEquals("3", data.getReceiverId());
		assertEquals("time2", data.getUpdatedAt());
		assertEquals(1, data.getTalkType().intValue());

		JsonObject json = gson.toJsonTree(data).getAsJsonObject();
		assertEquals("other", json.get("msg_text").getAsString());
		assertEquals("3", json.get("receiver_id").getAsString());
		assertEquals("time2", json.get("updated_at").getAsString());
		assertEquals(1, json.get("talk_type").getAsInt());
	}

	@Test
	void talkListResponseTest() {
		TalkListData data = new TalkListData("", "12", "hello", "", "2", "time", 1);
		List<TalkListData> rows = Collections.singletonList(data);
		TalkListResponse response = new TalkListResponse(200, rows);
		assertEquals(200, response.getCode().intValue());
		assertSame(rows, response.getData());
		response.setCode(201);
		response.setData(Collections.emptyList());
		assertEquals(201, response.getCode().intValue());
		assertTrue(response.getData().isEmpty());
		assertEquals(201, gson.toJsonTree(response).getAsJsonObject().get("code").getAsInt());
	}

	@Test
	void talkMessageTextRequestTest() {
		TalkMessageTextRequest request = new TalkMessageTextRequest("2", 1, "hello");
		assertEquals("2", request.getReceiverId());
		assertEquals(1, request.getTalkType().intValue());
		assertEquals("hello", request.getText());
		request.setReceiverId("3");
		request.setTalkType(1);
		request.setText("other");
		assertEquals("3", request.getReceiverId());
		assertEquals(1, request.getTalkType().intValue());
		assertEquals("other", request.getText());

		JsonObject json = gson.toJsonTree(request).getAsJsonObject();
		assertEquals("3", json.get("receiver_id").getAsString());
		assertEquals(1, json.get("talk_type").getAsInt());
		assertEquals("other", json.get("text").getAsString());
	}

	@Test
	void talkRecordsResponseTest() {
		ChatRecordData row = new ChatRecordData("", null, "hello", "time", 1, 1, "", "r", 1, "s");
		List<ChatRecordData> rows = Collections.singletonList(row);
		TalkRecordsResponse.Data data = new TalkRecordsResponse.Data(10L, 1, rows);
		assertEquals(10L, data.getLimit().longValue());
		assertEquals(1, data.getRecordId().intValue());
		assertSame(rows, data.getRows());
		data.setLimit(20L);
		data.setRecordId(2);
		data.setRows(Collections.emptyList());
		assertEquals(20L, data.getLimit().longValue());
		assertEquals(2, data.getRecordId().intValue());
		assertTrue(data.getRows().isEmpty());

		TalkRecordsResponse response = new TalkRecordsResponse(200, "OK", data);
		assertEquals(200, response.getCode().intValue());
		assertEquals("OK", response.getMessage());
		assertSame(data, response.getData());
		response.setCode(201);
		response.setMessage("Changed");
		response.setData(new TalkRecordsResponse.Data(1L, 0, Collections.emptyList()));
		assertEquals(201, response.getCode().intValue());
		assertEquals("Changed", response.getMessage());
		assertEquals(0, response.getData().getRecordId().intValue());

		JsonObject json = gson.toJsonTree(response).getAsJsonObject();
		JsonObject jsonData = json.getAsJsonObject("data");
		assertEquals(1L, jsonData.get("limit").getAsLong());
		assertEquals(0, jsonData.get("record_id").getAsInt());
	}

	@Test
	void uploadFileRequestTest() {
		UploadFileRequest request = new UploadFileRequest(0, "AQ==", "token");
		assertEquals(0, request.getFile());
		assertEquals("AQ==", request.getBase64());
		assertEquals("token", request.getAccessToken());
		request.setFile(1);
		request.setBase64("Ag==");
		request.setAccessToken("token2");
		assertEquals(1, request.getFile());
		assertEquals("Ag==", request.getBase64());
		assertEquals("token2", request.getAccessToken());
	}

	@Test
	void uploadFileResponseTest() {
		UploadFileResponse response = new UploadFileResponse();
		assertFalse(response.isSuccess());
		assertNull(response.getMessage());
		assertEquals(0, response.getCode());
		assertNull(response.getUrl());
		response.setSuccess(true);
		response.setMessage("ok");
		response.setCode(200);
		response.setUrl("/image.png");
		assertTrue(response.isSuccess());
		assertEquals("ok", response.getMessage());
		assertEquals(200, response.getCode());
		assertEquals("/image.png", response.getUrl());

		UploadFileResponse parsed = gson.fromJson("{\"success\":true,\"url\":\"/parsed.png\"}",
		                                          UploadFileResponse.class);
		assertTrue(parsed.isSuccess());
		assertEquals("/parsed.png", parsed.getUrl());
	}
}
