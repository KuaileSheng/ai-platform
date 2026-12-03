package com.platform.ai.api.model;

/**
 * 知识片段引用；id 为下发给模型的 K 编号，chunkId 用于数据库回查。
 */
public record Citation(String id, long chunkId, long documentId, String documentTitle,
                       String sectionPath, String content) {
}
