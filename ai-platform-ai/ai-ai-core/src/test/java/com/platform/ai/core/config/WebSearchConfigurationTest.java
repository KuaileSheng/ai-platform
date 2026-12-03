package com.platform.ai.core.config;

import com.platform.ai.api.tool.AiTool;
import com.platform.ai.api.web.AiWebSearchProvider;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class WebSearchConfigurationTest {

    @Test
    void shouldNotLoadWhenDisabled() {
        runner(new AiPlatformProperties()).run(context -> {
            assertThat(context).doesNotHaveBean(AiWebSearchProvider.class);
            assertThat(context).doesNotHaveBean(AiTool.class);
        });
    }

    @Test
    void shouldRegisterMockProviderAndExternalTool() {
        AiPlatformProperties properties = new AiPlatformProperties();
        properties.getWebSearch().setProvider("mock");
        runner(properties)
                .withPropertyValues("ai.platform.web-search.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(AiWebSearchProvider.class);
                    AiTool tool = context.getBean(AiTool.class);
                    assertThat(tool.code()).isEqualTo("web_search");
                    assertThat(tool.external()).isTrue();
                });
    }

    private ApplicationContextRunner runner(AiPlatformProperties properties) {
        return new ApplicationContextRunner()
                .withUserConfiguration(WebSearchConfiguration.class)
                .withBean(AiPlatformProperties.class, () -> properties);
    }
}
