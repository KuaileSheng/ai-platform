package com.platform.ai.api.web;

/**
 * 一次联网检索请求。
 *
 * @param query     检索词
 * @param maxResults 期望返回条数
 * @param freshness 时效范围：day / week / month / noLimit
 */
public record WebSearchRequest(String query, int maxResults, String freshness) {
}
