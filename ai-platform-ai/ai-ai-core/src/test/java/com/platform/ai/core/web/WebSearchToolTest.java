package com.platform.ai.core.web;

import com.platform.ai.api.model.WebCitation;
import com.platform.ai.api.web.AiWebSearchProvider;
import com.platform.ai.api.web.WebSearchRequest;
import com.platform.ai.api.web.WebSearchResult;
import com.platform.ai.core.config.AiPlatformProperties;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebSearchToolTest {

    @Test
    void shouldRecordWebCitationsWithWIds() throws Exception {
        AiPlatformProperties.WebSearch properties = new AiPlatformProperties.WebSearch();
        WebSearchTool tool = new WebSearchTool(new MockWebSearchProvider(), properties);

        WebCitationCollector.open();
        try {
            String output = tool.execute(Map.of("query", "杭州天气", "maxResults", 2));
            List<WebCitation> citations = WebCitationCollector.close();

            assertTrue(output.contains("\"id\":\"W1\""));
            assertEquals(2, citations.size());
            assertEquals("W1", citations.getFirst().id());
            assertEquals("W2", citations.getLast().id());
        } finally {
            WebCitationCollector.close();
        }
    }

    @Test
    void shouldDedupeSameUrlAcrossSearches() throws Exception {
        AiWebSearchProvider provider = new AiWebSearchProvider() {
            @Override
            public String code() {
                return "duplicate";
            }

            @Override
            public List<WebSearchResult> search(WebSearchRequest request) {
                return List.of(new WebSearchResult("同一条", "https://example.com/same",
                        "摘要", Instant.now(), "example.com"));
            }
        };
        WebSearchTool tool = new WebSearchTool(provider, new AiPlatformProperties.WebSearch());

        WebCitationCollector.open();
        try {
            tool.execute(Map.of("query", "第一次"));
            tool.execute(Map.of("query", "第二次"));
            assertEquals(1, WebCitationCollector.close().size());
        } finally {
            WebCitationCollector.close();
        }
    }

    @Test
    void shouldSkipNonHttpUrls() throws Exception {
        AiWebSearchProvider provider = new AiWebSearchProvider() {
            @Override
            public String code() {
                return "unsafe";
            }

            @Override
            public List<WebSearchResult> search(WebSearchRequest request) {
                return List.of(new WebSearchResult("危险链接", "javascript:alert(1)",
                        "摘要", Instant.now(), "example.com"));
            }
        };
        WebSearchTool tool = new WebSearchTool(provider, new AiPlatformProperties.WebSearch());

        WebCitationCollector.open();
        try {
            tool.execute(Map.of("query", "测试"));
            assertEquals(0, WebCitationCollector.close().size());
        } finally {
            WebCitationCollector.close();
        }
    }

    @Test
    void shouldRedactPersonalIdentifiersBeforeSearch() {
        assertEquals("联系[手机号] 或 [邮箱]", WebSearchQuerySanitizer.sanitize(
                "联系13800138000 或 test@example.com"));
    }
}
