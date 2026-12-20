package com.example.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 覆盖应用启动入口，使用禁用 Web 容器、懒加载和排除数据源自动配置的最小参数，
 * 避免单元测试连接外部数据库或占用监听端口。
 */
class ApplicationBootstrapTests {
	@Test
	void mainStartsMinimalContextTest() {
		assertNotNull(new ChatApplication());
		ChatApplication.main(new String[]{
				"--spring.main.web-application-type=none",
				"--spring.main.lazy-initialization=true",
				"--spring.main.register-shutdown-hook=false",
				"--spring.main.banner-mode=off",
				"--logging.level.root=OFF",
				"--spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
				+ "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
				+ "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration"
		});
	}
}
