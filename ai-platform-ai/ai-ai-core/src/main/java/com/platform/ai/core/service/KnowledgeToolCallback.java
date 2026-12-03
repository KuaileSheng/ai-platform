package com.platform.ai.core.service;

import com.platform.ai.api.model.Citation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * 本轮知识检索工具。
 *
 * <p>工具只接收检索词，知识库范围由服务端决定，模型不能指定库、租户或绕过授权。</p>
 */
public class KnowledgeToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeToolCallback.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final KnowledgeService knowledgeService;
    private final Long knowledgeBaseId;
    private final int limit;
    private final String relevanceQuery;
    private final Consumer<Map<String, Object>> eventPublisher;
    private final AtomicLong callSequence;

    /**
     * @param relevanceQuery 判断检索结果相关性的用户原始问题；为空时用工具检索词判断
     */
    public KnowledgeToolCallback(KnowledgeService knowledgeService, Long knowledgeBaseId, int limit,
                                 String relevanceQuery,
                                 Consumer<Map<String, Object>> eventPublisher,
                                 AtomicLong callSequence) {
        this.knowledgeService = knowledgeService;
        this.knowledgeBaseId = knowledgeBaseId;
        this.limit = limit;
        this.relevanceQuery = relevanceQuery;
        this.eventPublisher = eventPublisher;
        this.callSequence = callSequence;
    }

    /**
     * 只暴露检索词参数，知识库范围由服务端决定，模型不能指定库或租户。
     */
    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
                .name("search_knowledge")
                .description("检索本地知识库。第一次没有命中时换关键词或补充同义词再查。")
                .inputSchema("""
                        {"type":"object","properties":{"query":{"type":"string","description":"2~5个中文关键词"}},"required":["query"],"additionalProperties":false}
                        """)
                .build();
    }

    /**
     * 执行检索并把片段作为 JSON 返回给模型；失败也返回结构化 JSON，不中断生成。
     */
    @Override
    public String call(String toolInput) {
        long callId = callSequence.incrementAndGet();
        publish(callId, "running", null);
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> input = JSON.readValue(toolInput, Map.class);
            String query = String.valueOf(input.getOrDefault("query", ""));
            List<Citation> citations = relevanceQuery == null
                    ? knowledgeService.search(query, knowledgeBaseId, limit)
                    : knowledgeService.search(query, knowledgeBaseId, limit, relevanceQuery);
            log.info("知识工具检索 query={} 命中={} 引用={}",
                    query, citations.size(), citations.stream().map(Citation::id).toList());
            publish(callId, "success", "命中 " + citations.size() + " 个片段");
            return JSON.writeValueAsString(Map.of("success", true, "citations", citations));
        } catch (RuntimeException exception) {
            publish(callId, "failed", exception.getMessage());
            return JSON.writeValueAsString(Map.of(
                    "success", false,
                    "errorCode", "KNOWLEDGE_SEARCH_FAILED",
                    "errorMessage", exception.getMessage()));
        }
    }

    private void publish(long callId, String status, String message) {
        if (eventPublisher == null) {
            return;
        }
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("callId", callId);
        event.put("toolCode", "search_knowledge");
        event.put("toolName", "知识库检索");
        event.put("status", status);
        if (message != null) {
            event.put("message", message);
        }
        eventPublisher.accept(event);
    }
}
