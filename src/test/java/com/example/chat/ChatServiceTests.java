package com.example.chat;

import com.example.chat.datastructures.TalkDeleteRequest;
import com.example.chat.datastructures.TalkMessageTextRequest;
import com.example.chat.exceptions.BadGatewayException;
import com.example.chat.exceptions.BadRequestException;
import com.example.chat.exceptions.ForbiddenException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.websocket.RemoteEndpoint;
import javax.websocket.Session;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 覆盖聊天业务层的认证、参数边界、会话归属、离线投递、上传失败和连接替换行为。
 */
class ChatServiceTests {
	private final ChatRecordRepository records  = mock(ChatRecordRepository.class);
	private final ImageUploader        uploader = mock(ImageUploader.class);
	private final ChatService          service  =
			new ChatService(records, new MessageStore(records), uploader, new TestAuthenticator());

	@Test
	void invalidInputTest() {
		assertThrows(ForbiddenException.class, () -> service.getTalkList(10, "invalid"));
		assertThrows(BadRequestException.class, () -> service.getTalkList(0, "c1"));
		assertThrows(BadRequestException.class, () -> service.getTalkRecords(-1, "2", 1, 1L, "c1"));
		assertThrows(BadRequestException.class, () -> service.postTalkMessageText("s1",
		                                                                          new TalkMessageTextRequest("2", 1,
		                                                                                                     " ")));
		assertThrows(ForbiddenException.class, () -> service.talkDelete("c9", new TalkDeleteRequest("123")));
		verifyNoInteractions(records, uploader);
	}

	@Test
	void nullArgumentsTest() throws Exception {
		assertThrows(BadRequestException.class, () -> service.postTalkMessageText("c1", null));
		assertThrows(BadRequestException.class, () -> service.getTalkList(null, "c1"));
		assertThrows(BadRequestException.class, () -> service.getTalkRecords(null, "2", 1, 1L, "c1"));
		assertThrows(BadRequestException.class, () -> service.getTalkRecords(0, "2", 1, null, "c1"));
		assertThrows(BadRequestException.class, () -> service.talkDelete("c1", null));
		assertThrows(BadRequestException.class, () -> service.postTalkMessageImage("c1", 1, "2", null));
		verifyNoInteractions(records, uploader);
	}

	@Test
	void invalidUploadedUrlTest() throws Exception {
		when(uploader.upload(eq("c1"), any(byte[].class))).thenReturn(null, " ");
		for (int i = 0; i < 2; i++) {
			assertThrows(BadGatewayException.class, () -> service.postTalkMessageImage(
					"c1", 1, "2", new MockMultipartFile("image", new byte[]{1})));
		}
		verifyNoInteractions(records);
	}

	@Test
	void deleteScopesToAuthenticatedPartyTest() throws Exception {
		service.talkDelete("c1", new TalkDeleteRequest("123"));
		verify(records).talkDelete("1", "23");
		service.talkDelete("s3", new TalkDeleteRequest("123"));
		verify(records).talkDelete("12", "3");
	}

	@Test
	void offlineReceiverTest() throws Exception {
		service.postTalkMessageText("s2", new TalkMessageTextRequest("1", 1, "hello"));
		verify(records).save(argThat(record -> !record.getDirection() && !record.isSent()));
		verify(records).addTalkList("1", "2");
		verify(records, never()).updateChatRecord(any());
	}

	@Test
	void failedUploadTest() throws Exception {
		when(uploader.upload(eq("c1"), any())).thenThrow(new BadGatewayException());
		assertThrows(BadGatewayException.class, () -> service.postTalkMessageImage("c1", 1, "2",
		                                                                           new MockMultipartFile("image",
		                                                                                                 new byte[]{
				                                                                                                 1})));
		verifyNoInteractions(records);
	}

	@Test
	void lateCloseDoesNotRemoveReplacementTest() throws Exception {
		UserInfo             user    = new UserInfo(true, "2");
		Session              old     = mock(Session.class);
		Session              current = mock(Session.class);
		RemoteEndpoint.Async remote  = mock(RemoteEndpoint.Async.class);
		when(old.isOpen()).thenReturn(true);
		when(current.isOpen()).thenReturn(true);
		when(current.getAsyncRemote()).thenReturn(remote);
		when(remote.sendText(anyString())).thenReturn(CompletableFuture.completedFuture(null));
		when(records.save(any(ChatRecord.class))).thenAnswer(invocation -> {
			ChatRecord message = invocation.getArgument(0);
			message.setId(42);
			return message;
		});
		WebSocketUtil.addSession(user, old);
		WebSocketUtil.addSession(user, current);
		try {
			WebSocketUtil.deleteSession(user, old);
			service.postTalkMessageText("c1", new TalkMessageTextRequest("2", 1, "hello"));
			verify(old).close();
			verify(remote).sendText(contains("event_talk"));
			verify(records).updateChatRecord(42);
		} finally {
			WebSocketUtil.deleteSession(user, current);
		}
	}

	@Test
	void imageAndEmptyFileTest() throws Exception {
		MockMultipartFile empty = new MockMultipartFile("image", new byte[0]);
		assertThrows(BadRequestException.class, () -> service.postTalkMessageImage("s2", 1, "1", empty));
		verifyNoInteractions(uploader);
		when(uploader.upload(eq("s2"), any())).thenReturn("/image");
		when(records.addTalkList("1", "2")).thenReturn(1);
		service.postTalkMessageImage("s2", 1, "1", new MockMultipartFile("image", new byte[]{1}));
		verify(records).save(argThat(record -> record.getType() == 2 && "/image".equals(record.getContent())));
	}

	@Test
	void unreadableImageTest() throws Exception {
		org.springframework.web.multipart.MultipartFile file =
				mock(org.springframework.web.multipart.MultipartFile.class);
		when(file.getBytes()).thenThrow(new java.io.IOException());
		assertThrows(BadRequestException.class, () -> service.postTalkMessageImage("c1", 1, "2", file));
		verifyNoInteractions(records, uploader);
	}

	@Test
	void bothHistoryPathsTest() throws Exception {
		ChatRecord row = new ChatRecord(42, "1", "2", 10L, "hello", 1, false, true);
		when(records.getLatestTalkRecords("1", "2", 10L)).thenReturn(java.util.Collections.singletonList(row));
		when(records.getTalkRank("2", true, 10)).thenReturn(java.util.Collections.singletonList(row));
		assertEquals("1", service.getTalkList(10, "s2").getData().get(0).getReceiverId());
		assertEquals(42, service.getTalkRecords(0, "2", 1, 10L, "c1").getData().getRecordId().intValue());
		assertEquals(0, service.getTalkRecords(42, "1", 1, 10L, "s2").getData().getRecordId().intValue());
		verify(records).getTalkRecordsById(42, "1", "2", 10L);
	}

	@Test
	void failedWriteStopsDeliveryTest() {
		when(records.save(any(ChatRecord.class))).thenThrow(new IllegalStateException());
		assertThrows(IllegalStateException.class, () -> service.postTalkMessageText("c1",
		                                                                            new TalkMessageTextRequest("2", 1,
		                                                                                                       "hello")));
		verify(records, never()).addTalkList(anyString(), anyString());
		verify(records, never()).updateChatRecord(any());
	}
}
