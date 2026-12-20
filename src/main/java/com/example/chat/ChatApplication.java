package com.example.chat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 聊天服务启动入口。
 *
 * <p>启动内嵌 HTTP 容器、WebSocket 端点、数据库访问组件以及静态令牌认证器。
 * 运行前需通过环境变量提供数据源配置和服务端令牌映射。</p>
 */
@SpringBootApplication
public class ChatApplication {
	/**
	 * 启动 Spring Boot 应用。
	 *
	 * @param args 命令行参数
	 */
	public static void main(String[] args) {
		SpringApplication.run(ChatApplication.class, args);
	}
}
