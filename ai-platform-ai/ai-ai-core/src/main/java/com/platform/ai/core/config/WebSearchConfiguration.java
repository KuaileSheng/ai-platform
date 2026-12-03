package com.platform.ai.core.config;

import com.platform.ai.api.tool.AiTool;
import com.platform.ai.api.web.AiWebSearchProvider;
import com.platform.ai.core.web.BochaWebSearchProvider;
import com.platform.ai.core.web.MockWebSearchProvider;
import com.platform.ai.core.web.WebSearchTool;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * 联网检索装配；默认关闭，配置 {@code ai.platform.web-search.enabled=true} 后启用。
 */
@Configuration
@ConditionalOnProperty(prefix = "ai.platform.web-search", name = "enabled", havingValue = "true")
public class WebSearchConfiguration {

    /**
     * 业务仓可通过提供同类型 Bean 替换供应商。
     */
    @Bean
    @ConditionalOnMissingBean(AiWebSearchProvider.class)
    public AiWebSearchProvider aiWebSearchProvider(
            AiPlatformProperties properties, ObjectProvider<RestClient.Builder> restClientBuilder) {
        AiPlatformProperties.WebSearch config = properties.getWebSearch();
        return switch (config.getProvider().toLowerCase()) {
            case "mock" -> new MockWebSearchProvider();
            case "bocha" -> new BochaWebSearchProvider(
                    restClientBuilder.getIfAvailable(RestClient::builder),
                    config.getBaseUrl(), config.getApiKey(), config.getTimeout());
            default -> throw new IllegalArgumentException(
                    "不支持的联网检索供应商：" + config.getProvider());
        };
    }

    @Bean
    public AiTool webSearchTool(AiWebSearchProvider provider, AiPlatformProperties properties) {
        return new WebSearchTool(provider, properties.getWebSearch());
    }
}
