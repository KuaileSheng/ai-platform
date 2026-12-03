package com.platform.ai.api.model;

/**
 * 一次对话请求；sessionId 为空表示新建会话。
 */
public record ChatRequest(Long sessionId, Long expertId, Long knowledgeBaseId, String content) {
}
