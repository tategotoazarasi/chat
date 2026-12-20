package com.example.chat;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 校验临时对象、已持久化对象以及更新投递状态后的实体相等性。
 */
class EntityTests {
	@Test
	void identityTest() {
		ChatRecord      first   = new ChatRecord();
		ChatRecord      second  = new ChatRecord();
		Set<ChatRecord> records = new HashSet<>();
		records.add(first);
		assertTrue(first.equals(first));
		assertFalse(first.equals(null));
		assertNotEquals(first, second);
		first.setId(1);
		second.setId(2);
		assertNotEquals(first, second);
		second.setId(1);
		second.setSent(true);
		assertEquals(first, second);
		assertTrue(records.contains(second));
	}
}
