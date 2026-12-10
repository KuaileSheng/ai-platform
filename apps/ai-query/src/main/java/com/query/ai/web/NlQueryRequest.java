package com.query.ai.web;

/**
 * 自然语言取数请求。
 *
 * @param sessionId      会话 id；为空表示新建会话
 * @param datasourceCode 数据源编码
 * @param question       自然语言问题
 * @param maxRows        客户端返回行数，只能调小
 */
public record NlQueryRequest(Long sessionId, String datasourceCode, String question,
                             Integer maxRows) {
}
