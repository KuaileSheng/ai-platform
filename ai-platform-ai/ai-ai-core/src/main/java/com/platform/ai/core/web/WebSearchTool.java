package com.platform.ai.core.web;

import com.platform.ai.api.model.WebCitation;
import com.platform.ai.api.tool.AiTool;
import com.platform.ai.api.web.AiWebSearchProvider;
import com.platform.ai.api.web.WebSearchRequest;
import com.platform.ai.api.web.WebSearchResult;
import com.platform.ai.core.config.AiPlatformProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

/**
 * 联网搜索工具。
 *
 * <p>只返回供应商的标题、URL 和摘要，不抓取网页正文；结果属于外部不可信数据，
 * 由系统提示词要求模型只当资料使用。企业受限范围通过 {@link #external()} 排除此工具。</p>
 */
public class WebSearchTool implements AiTool {

    private static final Logger log = LoggerFactory.getLogger(WebSearchTool.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MIN_RESULTS = 1;
    private static final int MAX_RESULTS = 8;

    private final AiWebSearchProvider provider;
    private final AiPlatformProperties.WebSearch properties;

    public WebSearchTool(AiWebSearchProvider provider, AiPlatformProperties.WebSearch properties) {
        this.provider = provider;
        this.properties = properties;
    }

    @Override
    public String code() {
        return "web_search";
    }

    @Override
    public String name() {
        return "联网搜索";
    }

    @Override
    public String description() {
        return "搜索公开互联网获取实时信息；企业系统内部问题优先使用知识库和业务工具。";
    }

    @Override
    public boolean external() {
        return true;
    }

    @Override
    public String inputSchema() {
        return """
                {"type":"object","properties":{
                  "query":{"type":"string","description":"检索词，2~8个关键词"},
                  "maxResults":{"type":"integer","minimum":1,"maximum":8,"description":"返回条数"},
                  "freshness":{"type":"string","enum":["day","week","month","noLimit"],"description":"时效范围"}
                },"required":["query"],"additionalProperties":false}
                """;
    }

    @Override
    public String execute(Map<String, Object> arguments) throws Exception {
        Map<String, Object> input = arguments == null ? Map.of() : arguments;
        String query = WebSearchQuerySanitizer.sanitize(
                String.valueOf(input.getOrDefault("query", "")));
        if (query.isBlank()) {
            return error("WEB_SEARCH_INVALID_QUERY", "检索词不能为空");
        }
        int maxResults = clamp(parseInt(input.get("maxResults"), properties.getMaxResults()),
                MIN_RESULTS, MAX_RESULTS);
        String freshness = normalizeFreshness(
                input.get("freshness") == null ? null : String.valueOf(input.get("freshness")));
        try {
            List<WebSearchResult> searched = provider.search(
                    new WebSearchRequest(query, maxResults, freshness));
            List<WebSearchResult> results = searched == null
                    ? List.of()
                    : searched.stream().limit(maxResults).toList();
            List<WebCitation> citations = WebCitationCollector.record(results);
            log.info("联网检索 provider={} query={} 命中={} 引用={}",
                    provider.code(), query, results.size(),
                    citations.stream().map(WebCitation::id).toList());
            return JSON.writeValueAsString(Map.of(
                    "success", true,
                    "query", query,
                    "citations", citations));
        } catch (RuntimeException exception) {
            log.warn("联网检索失败 provider={} query={}", provider.code(), query, exception);
            return error("WEB_SEARCH_FAILED",
                    exception.getMessage() == null ? "联网检索失败" : exception.getMessage());
        }
    }

    private String error(String code, String message) {
        return JSON.writeValueAsString(Map.of(
                "success", false,
                "errorCode", code,
                "errorMessage", message));
    }

    private static int parseInt(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    private static String normalizeFreshness(String value) {
        if (value == null) {
            return "noLimit";
        }
        return switch (value) {
            case "day", "week", "month", "noLimit" -> value;
            default -> "noLimit";
        };
    }
}
