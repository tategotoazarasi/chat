package com.example.chat;

import okhttp3.OkHttpClient;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;

/**
 * 为本地回环 WSS 和 HTTPS 测试生成临时证书并创建只信任该测试环境的 OkHttp 客户端。
 *
 * <p>证书文件在测试运行时由 keytool 生成到临时目录，不提交到仓库，也不用于生产环境。</p>
 */
final class TlsTestSupport {
	/**
	 * 临时 PKCS12 密钥库口令。
	 */
	static final String STORE_PASSWORD = "changeit";
	/**
	 * 临时证书别名。
	 */
	static final String KEY_ALIAS      = "chat-test";
	/**
	 * 临时证书通用名称和 SAN 中的回环地址。
	 */
	private static final String LOOPBACK_HOST = "127.0.0.1";
	/**
	 * 共享的临时 PKCS12 密钥库路径，首次调用时生成。
	 */
	private static volatile Path keyStorePath;

	private TlsTestSupport() {
	}

	/**
	 * 返回本次测试进程使用的临时密钥库路径。
	 *
	 * @return PKCS12 密钥库路径
	 */
	static Path keyStorePath() {
		Path existing = keyStorePath;
		if (existing != null) {
			return existing;
		}
		synchronized (TlsTestSupport.class) {
			if (keyStorePath == null) {
				keyStorePath = generateKeyStore();
			}
			return keyStorePath;
		}
	}

	/**
	 * 创建服务端 TLS 上下文，加载临时自签名证书。
	 *
	 * @return 服务端 SSLContext
	 */
	static SSLContext serverSslContext() {
		try {
			KeyStore keyStore = KeyStore.getInstance("PKCS12");
			try (InputStream input = Files.newInputStream(keyStorePath())) {
				keyStore.load(input, STORE_PASSWORD.toCharArray());
			}
			KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(
					KeyManagerFactory.getDefaultAlgorithm());
			keyManagerFactory.init(keyStore, STORE_PASSWORD.toCharArray());
			SSLContext context = SSLContext.getInstance("TLS");
			context.init(keyManagerFactory.getKeyManagers(), null, new SecureRandom());
			return context;
		} catch (IOException | GeneralSecurityException e) {
			throw new IllegalStateException("Cannot load test TLS keystore", e);
		}
	}

	/**
	 * 创建只用于本地回环测试的 OkHttp 客户端。
	 *
	 * <p>客户端信任运行时生成的自签名证书，但主机名校验只接受 127.0.0.1 和 localhost。</p>
	 *
	 * @return OkHttp 客户端
	 */
	static OkHttpClient loopbackClient() {
		try {
			X509TrustManager trustManager = new X509TrustManager() {
				@Override
				public void checkClientTrusted(X509Certificate[] chain, String authType) {
				}

				@Override
				public void checkServerTrusted(X509Certificate[] chain, String authType) {
				}

				@Override
				public X509Certificate[] getAcceptedIssuers() {
					return new X509Certificate[0];
				}
			};
			SSLContext context = SSLContext.getInstance("TLS");
			context.init(null, new TrustManager[]{trustManager}, new SecureRandom());
			return new OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS)
			                                  .readTimeout(10, TimeUnit.SECONDS)
			                                  .writeTimeout(10, TimeUnit.SECONDS)
			                                  .callTimeout(20, TimeUnit.SECONDS)
			                                  .sslSocketFactory(context.getSocketFactory(), trustManager)
			                                  .hostnameVerifier((hostname, session) ->
					                                  LOOPBACK_HOST.equals(hostname) ||
					                                  "localhost".equals(hostname))
			                                  .build();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("Cannot create loopback test HTTP client", e);
		}
	}

	/**
	 * 释放测试客户端持有的线程池和连接。
	 *
	 * @param client 测试客户端
	 */
	static void shutdown(OkHttpClient client) {
		client.dispatcher().executorService().shutdown();
		client.connectionPool().evictAll();
	}

	private static Path generateKeyStore() {
		try {
			Path directory = Files.createTempDirectory("chat-tls-test-");
			Path keyStore = directory.resolve("server.p12");
			String keytool = keytoolExecutable();
			ProcessBuilder builder = new ProcessBuilder(keytool, "-genkeypair", "-alias", KEY_ALIAS,
			                                           "-keyalg", "RSA", "-keysize", "2048", "-validity", "1",
			                                           "-keystore", keyStore.toString(), "-storetype", "PKCS12",
			                                           "-storepass", STORE_PASSWORD, "-keypass", STORE_PASSWORD,
			                                           "-dname",
			                                           "CN=127.0.0.1, OU=Test, O=Test, L=Test, ST=Test, C=CN",
			                                           "-ext", "SAN=ip:127.0.0.1,dns:localhost");
			Process process = builder.redirectErrorStream(true).start();
			String output = readProcessOutput(process.getInputStream());
			int exit = process.waitFor();
			if (exit != 0) {
				throw new IllegalStateException("keytool failed with exit " + exit + ": " + output);
			}
			// JVM 按注册逆序删除，先注册目录再注册文件，退出时可先删文件再删空目录。
			directory.toFile().deleteOnExit();
			keyStore.toFile().deleteOnExit();
			return keyStore;
		} catch (IOException e) {
			throw new IllegalStateException("Cannot generate test TLS keystore", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while generating test TLS keystore", e);
		}
	}

	private static String keytoolExecutable() {
		Path javaHome = Paths.get(System.getProperty("java.home"));
		Path candidate = javaHome.resolve("bin").resolve("keytool");
		if (Files.isExecutable(candidate)) {
			return candidate.toString();
		}
		Path parent = javaHome.getParent();
		if (parent != null) {
			Path parentCandidate = parent.resolve("bin").resolve("keytool");
			if (Files.isExecutable(parentCandidate)) {
				return parentCandidate.toString();
			}
		}
		return "keytool";
	}

	private static String readProcessOutput(InputStream input) throws IOException {
		StringBuilder output = new StringBuilder();
		try (BufferedReader reader = new BufferedReader(
				new InputStreamReader(input, StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				output.append(line).append('\n');
			}
		}
		return output.toString();
	}
}
