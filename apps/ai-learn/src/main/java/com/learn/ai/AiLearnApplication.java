package com.learn.ai;

import com.learn.ai.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * ai-learn 启动入口。
 *
 * <p>单模块 Spring Boot 应用：内嵌 Tomcat 提供页面和 API，启动时执行 schema.sql，
 * 再由 ApplicationRunner 播种模型配置和同步代码注册的工具。</p>
 */
@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class AiLearnApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiLearnApplication.class, args);
    }
}
