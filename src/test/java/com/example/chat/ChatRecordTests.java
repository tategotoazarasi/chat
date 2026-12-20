package com.example.chat;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 校验聊天记录实体的字段访问、协议转换和卖家/买家视角差异。
 */
class ChatRecordTests {
	private final Gson gson = new Gson();

	@Test
	void buyerTextTest() {
		ChatRecord record = new ChatRecord(1, "1", "23", 0L, "你好", ChatRecord.TYP_TEXT, false, true);
		JsonObject data   = gson.toJsonTree(record.toChatRecordData()).getAsJsonObject();
		assertEquals("你好", data.get("content").getAsString());
		assertFalse(data.has("file"));
		assertEquals("1970-01-01 08:00:00", data.get("created_at").getAsString());
		assertEquals("1", data.get("user_id").getAsString());
		assertEquals("23", data.get("receiver_id").getAsString());
		assertEquals("123", record.toTalkListResponseData(true).getId());
	}

	@Test
	void shopImageTest() {
		ChatRecord record = new ChatRecord(2, "1", "23", 0L, "/file", ChatRecord.TYP_IMG, false, false);
		JsonObject data   = gson.toJsonTree(record.toChatRecordData()).getAsJsonObject();
		assertFalse(data.has("content"));
		assertEquals("/file", data.getAsJsonObject("file").get("url").getAsString());
		assertEquals("23", data.get("user_id").getAsString());
		assertEquals("1", data.get("receiver_id").getAsString());
		assertEquals("[图片]", record.toTalkListResponseData(false).getMsgText());
	}

	@Test
	void gettersAndSettersTest() {
		ChatRecord record = new ChatRecord();
		record.setId(7);
		record.setBuyerId("buyer");
		record.setShopId("shop");
		record.setTimestamp(1234L);
		record.setContent("content");
		record.setType(ChatRecord.TYP_CARD);
		record.setSent(true);
		record.setDirection(true);

		assertEquals(7, record.getId().intValue());
		assertEquals("buyer", record.getBuyerId());
		assertEquals("shop", record.getShopId());
		assertEquals(1234L, record.getTimestamp());
		assertEquals("content", record.getContent());
		assertEquals(ChatRecord.TYP_CARD, record.getType());
		assertTrue(record.isSent());
		assertTrue(record.getDirection());
	}

	@Test
	void listSummaryUsesViewerPerspectiveTest() {
		ChatRecord record = new ChatRecord(3, "buyer", "shop", 0L, "hello", ChatRecord.TYP_TEXT, true, true);
		assertEquals("shop", record.toTalkListResponseData(false).getReceiverId());
		assertEquals("buyer", record.toTalkListResponseData(true).getReceiverId());
		assertEquals("hello", record.toTalkListResponseData(false).getMsgText());
		assertEquals("2022-08-04 13:41:49",
		             new ChatRecord(4, "buyer", "shop", 1659591709000L, "hello", ChatRecord.TYP_TEXT, false, true)
				             .toChatRecordData().getCreatedAt());
	}
}
