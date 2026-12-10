package com.query.ai;

import com.query.ai.auth.AppProperties;
import com.query.ai.config.QueryProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 自然语言取数 Demo 启动类。
 *
 * <p>本应用是 AI Platform 的第二个业务垂直切片：复用框架的模型配置与当前用户 SPI，
 * 自己维护数据源、取数语义、SQL 护栏、审计和评测。</p>
 */
@SpringBootApplication
@EnableConfigurationProperties({AppProperties.class, QueryProperties.class})
public class AiQueryApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiQueryApplication.class, args);
    }
}
