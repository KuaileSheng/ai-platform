package com.platform.ai.core.web;

import com.platform.ai.api.model.WebCitation;
import com.platform.ai.api.web.WebSearchResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单轮对话内的联网引用收集器。
 *
 * <p>WebSearchTool 是单例，无法直接持有某轮对话的结果；ChatService 在虚拟线程
 * 开始生成前 {@link #open()}，结束后 {@link #close()}，工具在同一个线程执行时
 * 把结果登记进来。按 URL 去重，编号从 W1 开始。</p>
 */
public final class WebCitationCollector {

    private static final ThreadLocal<Map<String, WebCitation>> CURRENT = new ThreadLocal<>();

    private WebCitationCollector() {
    }

    public static void open() {
        CURRENT.set(new LinkedHashMap<>());
    }

    public static List<WebCitation> close() {
        Map<String, WebCitation> citations = CURRENT.get();
        CURRENT.remove();
        return citations == null ? List.of() : List.copyOf(citations.values());
    }

    static List<WebCitation> record(List<WebSearchResult> results) {
        Map<String, WebCitation> citations = CURRENT.get();
        if (citations == null || results == null || results.isEmpty()) {
            return List.of();
        }
        List<WebCitation> added = new ArrayList<>();
        for (WebSearchResult result : results) {
            if (result == null || !isHttpUrl(result.url())) {
                continue;
            }
            WebCitation existing = citations.get(result.url());
            if (existing != null) {
                added.add(existing);
                continue;
            }
            WebCitation citation = new WebCitation(
                    "W" + (citations.size() + 1),
                    result.title(), result.url(), result.snippet(),
                    result.publishedAt(), result.site());
            citations.put(result.url(), citation);
            added.add(citation);
        }
        return added;
    }

    /**
     * 只接受 http/https，防止搜索供应商返回 javascript: 等可执行链接。
     */
    private static boolean isHttpUrl(String url) {
        return url != null && (url.startsWith("https://") || url.startsWith("http://"));
    }
}
