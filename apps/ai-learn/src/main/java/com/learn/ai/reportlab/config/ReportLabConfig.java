package com.learn.ai.reportlab.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 报表缓存实验台装配。
 *
 * <p>ai-learn 主应用没有开启调度，这里单独为本模块开启，避免影响原有 AI 链路。</p>
 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(ReportLabProperties.class)
public class ReportLabConfig {
}
