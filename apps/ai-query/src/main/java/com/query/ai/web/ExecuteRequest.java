package com.query.ai.web;

/**
 * M1 手写 SQL 调试请求；M3 会新增自然语言请求。
 *
 * @param datasourceCode 数据源编码
 * @param question       可选问题描述，用于审计标题
 * @param sql            待执行 SQL
 * @param maxRows        客户端返回行数，只能调小
 */
public record ExecuteRequest(String datasourceCode, String question, String sql, Integer maxRows) {
}
