package com.example.chat.config;

import com.example.chat.ChatServerWs;
import com.example.chat.MyUserAuthenticator;
import com.example.chat.UserAuthenticator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.server.standard.ServerEndpointExporter;
import org.springframework.web.socket.server.standard.ServerEndpointRegistration;

import javax.websocket.HandshakeResponse;
import javax.websocket.server.HandshakeRequest;
import javax.websocket.server.ServerEndpointConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * WebSocket 端点配置。
 *
 * <p>每条连接由 Spring 创建独立的 {@link ChatServerWs} 实例，避免连接之间共享用户身份。
 * 握手阶段只从 HTTP 头中提取一个唯一的 {@code accessToken}，认证完成后立即从连接属性中移除。</p>
 */
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class WebSocketConfig {
	/**
	 * 从进程环境读取服务端令牌映射，避免将密钥保存在配置文件和源码中。
	 *
	 * <p>未配置或配置为空时返回拒绝全部令牌的认证器；配置格式错误时在启动阶段快速失败。</p>
	 *
	 * @return 静态令牌认证器
	 */
	@Bean
	public UserAuthenticator userAuthenticator() {
		return new MyUserAuthenticator(System.getenv("CHAT_ACCESS_TOKENS"));
	}

	/**
	 * 将 Spring 管理的 WebSocket 端点注册到内嵌容器。
	 *
	 * @return 端点导出器
	 */
	@Bean
	public ServerEndpointExporter serverEndpointExporter() {
		return new ServerEndpointExporter();
	}

	/**
	 * 注册聊天 WebSocket 端点并配置握手凭据提取。
	 *
	 * <p>提取前先清除历史属性，防止同一注册模板残留上一条连接的令牌。
	 * 由于 HTTP 头名称大小写不敏感，这里汇总所有大小写变体的同名头，
	 * 只有总取值恰好为一个且非空时才写入连接属性，避免重复头绕过唯一性校验。</p>
	 *
	 * @return 聊天端点注册信息
	 */
	@Bean
	public ServerEndpointRegistration chatEndpoint() {
		return new ServerEndpointRegistration("/chat", ChatServerWs.class) {
			@Override
			public void modifyHandshake(ServerEndpointConfig config, HandshakeRequest request,
			                            HandshakeResponse response) {
				config.getUserProperties().remove("accessToken");
				List<String> tokens  = new ArrayList<>();
				Map<String, List<String>> headers = request.getHeaders();
				if (headers != null) {
					for (Map.Entry<String, List<String>> header : headers.entrySet()) {
						if ("accessToken".equalsIgnoreCase(header.getKey()) && header.getValue() != null) {
							tokens.addAll(header.getValue());
						}
					}
				}
				if (tokens.size() == 1) {
					String token = tokens.get(0);
					if (token != null && !token.isEmpty()) {
						config.getUserProperties().put("accessToken", token);
					}
				}
			}
		};
	}
}
