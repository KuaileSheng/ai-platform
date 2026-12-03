package com.platform.ai.core.web;

import com.platform.ai.api.web.AiWebSearchProvider;
import com.platform.ai.api.web.WebSearchRequest;
import com.platform.ai.api.web.WebSearchResult;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * 博查 Web Search 供应商实现。
 *
 * <p>只调用搜索接口并返回摘要，不抓取网页正文。接口文档：
 * {@code https://api.bochaai.com/v1/web-search}。</p>
 */
public class BochaWebSearchProvider implements AiWebSearchProvider {

    private final RestClient client;
    private final String apiKey;

    public BochaWebSearchProvider(RestClient.Builder builder, String baseUrl, String apiKey,
                                  Duration timeout) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("已启用联网搜索，但 ai.platform.web-search.api-key 为空");
        }
        this.apiKey = apiKey;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) timeout.toMillis());
        factory.setReadTimeout((int) timeout.toMillis());
        this.client = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public String code() {
        return "bocha";
    }

    @Override
    public List<WebSearchResult> search(WebSearchRequest request) {
        BochaResponse response = client.post()
                .uri("/v1/web-search")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "query", request.query(),
                        "count", request.maxResults(),
                        "summary", true,
                        "freshness", freshness(request.freshness())))
                .retrieve()
                .body(BochaResponse.class);
        if (response == null || response.data() == null
                || response.data().webPages() == null
                || response.data().webPages().value() == null) {
            return List.of();
        }
        return response.data().webPages().value().stream()
                .filter(item -> item.url() != null && !item.url().isBlank())
                .limit(request.maxResults())
                .map(item -> new WebSearchResult(
                        blankTo(item.name(), item.url()),
                        item.url(),
                        blankTo(item.summary(), item.snippet()),
                        parseInstant(item.datePublished()),
                        blankTo(item.siteName(), host(item.url()))))
                .toList();
    }

    private static String freshness(String value) {
        return switch (value == null ? "noLimit" : value) {
            case "day" -> "oneDay";
            case "week" -> "oneWeek";
            case "month" -> "oneMonth";
            default -> "noLimit";
        };
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String host(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? "" : host;
        } catch (IllegalArgumentException exception) {
            return "";
        }
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (RuntimeException ignored) {
            // 继续尝试其它常见格式。
        }
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (RuntimeException ignored) {
            // 继续尝试无时区格式。
        }
        try {
            return LocalDateTime.parse(value).toInstant(ZoneOffset.UTC);
        } catch (RuntimeException ignored) {
            // 继续尝试纯日期。
        }
        try {
            return LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public record BochaResponse(BochaData data) {
    }

    public record BochaData(BochaWebPages webPages) {
    }

    public record BochaWebPages(List<BochaItem> value) {
    }

    public record BochaItem(String name, String url, String snippet, String summary,
                            String siteName, String datePublished) {
    }
}
