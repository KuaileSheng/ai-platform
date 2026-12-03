package com.platform.ai.starter;

import com.platform.ai.api.AiCurrentUserProvider;
import com.platform.ai.core.config.AiPlatformProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;

/**
 * AI Platform Starter 自动装配。
 *
 * <p>扫描框架 core/web 包，并把当前用户适配作为可覆盖 SPI 暴露给业务仓。</p>
 */
@AutoConfiguration
@EnableConfigurationProperties(AiPlatformProperties.class)
@ComponentScan(basePackages = {"com.platform.ai.core", "com.platform.ai.web"})
public class AiPlatformAutoConfiguration {

    /**
     * 业务仓未提供认证适配时的兜底用户；生产项目应覆盖此 Bean。
     */
    @Bean
    @ConditionalOnMissingBean(AiCurrentUserProvider.class)
    public AiCurrentUserProvider anonymousCurrentUserProvider() {
        return () -> "anonymous";
    }
}
