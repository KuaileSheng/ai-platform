package com.platform.ai.api.web;

import java.time.Instant;

/**
 * 联网检索结果；内容来自外部站点，属于不可信数据。
 */
public record WebSearchResult(String title, String url, String snippet,
                              Instant publishedAt, String site) {
}
