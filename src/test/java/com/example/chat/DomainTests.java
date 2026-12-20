package com.example.chat;

import org.junit.jupiter.api.Test;

/**
 * 将离线可运行的领域检查分别纳入 Maven 测试报告。
 */
class DomainTests {
	@Test void authenticationTest() throws Exception {
		DomainChecks.authentication();
	}

	@Test void boundariesTest() throws Exception {
		DomainChecks.boundaries();
	}

	@Test void randomPairsTest() throws Exception {
		DomainChecks.randomPairs();
	}

	@Test void concurrentReadsTest() throws Exception {
		DomainChecks.concurrentReads();
	}
}
