package com.example.chat;

import com.example.chat.exceptions.BadRequestException;
import com.example.chat.exceptions.ForbiddenException;

import java.util.Arrays;
import java.util.Collections;
import java.util.Random;
import java.util.concurrent.*;

/**
 * 仅依赖 JDK 的领域回归检查。可由 JUnit 调用，也可在离线开发环境直接运行。
 * 随机序列固定，线程异常由 Future 传回主线程。
 */
public final class DomainChecks {
	private static final String   FIRST  = repeat('a', 32);
	private static final String   SECOND = repeat('b', 128);
	private static final String   CONFIG = FIRST + "=c1," + SECOND + "=s23";
	private static final UserInfo BUYER  = new UserInfo(false, "1");
	private static final UserInfo SHOP   = new UserInfo(true, "23");

	private static String repeat(char value, int count) {
		char[] chars = new char[count];
		Arrays.fill(chars, value);
		return new String(chars);
	}

	private static void check(boolean condition) {
		if (!condition) {
			throw new AssertionError("Domain invariant violated");
		}
	}

	private static void expect(Class<? extends Exception> type, Action action) throws Exception {
		try {
			action.run();
		} catch (Exception e) {
			if (!type.isInstance(e)) {
				throw e;
			}
			return;
		}
		throw new AssertionError("Missing " + type.getSimpleName());
	}

	/**
	 * 覆盖空配置、重复令牌、错误角色、无效 ID、身份隔离及合法令牌两端边界。
	 */
	static void authentication() throws Exception {
		for (String empty : new String[]{null, ""}) {
			expect(ForbiddenException.class, () -> new MyUserAuthenticator(empty).authenticate(FIRST));
		}
		for (String invalid : new String[]{"x", "x=c1", FIRST + "=x1", FIRST + "=s", FIRST + "=cA",
		                                   FIRST + "=", CONFIG + "," + FIRST + "=s2", CONFIG + ",", SECOND + "b=s1",
		                                   repeat('a', 31) + "=c1", SECOND + "x=s1",
		                                   FIRST.substring(0, 31) + "!=c1"}) {
			expect(IllegalArgumentException.class, () -> new MyUserAuthenticator(invalid));
		}
		MyUserAuthenticator auth = new MyUserAuthenticator(CONFIG);
		for (String token : new String[]{null, "", "c1", "s23", FIRST + "x"}) {
			expect(ForbiddenException.class, () -> auth.authenticate(token));
		}
		check(auth.authenticate(FIRST).equals(BUYER));
		check(auth.authenticate(SECOND).equals(SHOP));
		check(BUYER.equals(BUYER) && !BUYER.equals(null) && !BUYER.equals(SHOP));
		check(!BUYER.equals(new UserInfo(false, "2")));
		check(BUYER.hashCode() == auth.authenticate(FIRST).hashCode());
		check(SHOP.hashCode() == auth.authenticate(SECOND).hashCode());
		expect(NullPointerException.class, () -> new UserInfo(false, null));
	}

	/**
	 * 单独翻转短路条件，验证每个拒绝分支和临界值。
	 */
	static void boundaries() throws Exception {
		for (String id : new String[]{null, "", " ", "a/b", "A", repeat('a', 21)}) {
			expect(BadRequestException.class, () -> Conversation.of(BUYER, id));
		}
		for (String id : new String[]{null, "1", repeat('a', 41), "1 "}) {
			expect(BadRequestException.class, () -> Conversation.fromList(BUYER, id));
		}
		expect(ForbiddenException.class, () -> Conversation.fromList(BUYER, "231"));
		expect(ForbiddenException.class, () -> Conversation.fromList(SHOP, "231"));
		check(Conversation.of(BUYER, "a").buyer.equals("1"));
		check(Conversation.of(BUYER, "a0_-").shop.equals("a0_-"));
		check(Conversation.of(BUYER, repeat('a', 20)).buyer.equals("1"));
		String buyer20 = repeat('a', 20);
		String shop20  = repeat('b', 20);
		check(Conversation.fromList(new UserInfo(false, buyer20), buyer20 + shop20).shop.equals(shop20));
		check(Conversation.fromList(new UserInfo(true, shop20), buyer20 + shop20).buyer.equals(buyer20));
		check(Conversation.fromList(BUYER, "123").shop.equals("23"));
		check(Conversation.fromList(new UserInfo(false, "12"), "123").shop.equals("3"));
		check(Conversation.fromList(SHOP, "123").buyer.equals("1"));
		String emoji = String.join("", Collections.nCopies(16384, "\uD83D\uDE00"));
		for (String text : new String[]{null, "", "  \t", repeat('a', 65536), repeat('中', 21846), emoji}) {
			expect(BadRequestException.class, () -> Conversation.checkText(text));
		}
		Conversation.checkText(repeat('中', 21845));
		Conversation.checkText(repeat('a', 65535));
		Conversation.checkText(emoji.substring(0, emoji.length() - 2));
		for (long limit : new long[]{Long.MIN_VALUE, 0, 101, Long.MAX_VALUE}) {
			expect(BadRequestException.class, () -> Conversation.checkLimit(limit));
		}
		Conversation.checkLimit(1);
		Conversation.checkLimit(100);
		Conversation.checkType(1);
		expect(BadRequestException.class, () -> Conversation.checkType(null));
		expect(BadRequestException.class, () -> Conversation.checkType(2));
	}

	/**
	 * 多种 ID 长度与角色组合都应还原同一对参与者。
	 */
	static void randomPairs() throws Exception {
		Random random   = new Random(20261220L);
		String alphabet = "abcdefghijklmnopqrstuvwxyz0123456789_-";
		for (int i = 0; i < 10000; i++) {
			String       buyer = randomId(random, alphabet);
			String       shop  = randomId(random, alphabet);
			UserInfo     user  = random.nextBoolean() ? new UserInfo(false, buyer) : new UserInfo(true, shop);
			Conversation pair  = Conversation.fromList(user, buyer + shop);
			check(pair.buyer.equals(buyer) && pair.shop.equals(shop));
			Conversation direct = Conversation.of(user, user.isShop() ? buyer : shop);
			check(direct.buyer.equals(buyer) && direct.shop.equals(shop));
		}
	}

	private static String randomId(Random random, String alphabet) {
		int    length = 1 + random.nextInt(20);
		char[] chars  = new char[length];
		for (int i = 0; i < chars.length; i++) {
			chars[i] = alphabet.charAt(random.nextInt(alphabet.length()));
		}
		return new String(chars);
	}

	/**
	 * 共享一个认证器，检查并发读取时不同角色不会互相覆盖。
	 */
	static void concurrentReads() throws Exception {
		MyUserAuthenticator auth     = new MyUserAuthenticator(CONFIG);
		ExecutorService     executor = Executors.newFixedThreadPool(8);
		try {
			CountDownLatch start   = new CountDownLatch(1);
			Future<?>[]    workers = new Future<?>[8];
			for (int i = 0; i < workers.length; i++) {
				final boolean shop = i % 2 == 0;
				workers[i] = executor.submit(() -> {
					start.await();
					for (int j = 0; j < 25000; j++) {
						UserInfo user = auth.authenticate(shop ? SECOND : FIRST);
						check(user.isShop() == shop);
						check(Conversation.fromList(user, "123").shop.equals("23"));
					}
					return null;
				});
			}
			start.countDown();
			for (Future<?> worker : workers) {
				worker.get(30, TimeUnit.SECONDS);
			}
		} finally {
			executor.shutdownNow();
		}
	}

	public static void main(String[] args) throws Exception {
		authentication();
		boundaries();
		randomPairs();
		concurrentReads();
		System.out.println(
				"Domain checks passed: boundaries, authentication, 10000 random pairs, 200000 concurrent reads");
	}

	interface Action {
		void run() throws Exception;
	}
}
