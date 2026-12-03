package com.platform.ai.api.model;

import java.time.Instant;

/**
 * 联网引用；id 为下发给模型的 W 编号，url 供前端展示可点击来源。
 */
public record WebCitation(String id, String title, String url, String snippet,
                         Instant publishedAt, String site) {
}
