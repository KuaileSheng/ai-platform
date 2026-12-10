package com.query.ai.web;

import com.query.ai.execute.QueryResult;

import java.util.List;
import java.util.Map;

/**
 * 取数执行结果。
 *
 * @param turnId    审计轮次；-1 表示审计写入失败
 * @param sql       实际执行的 SQL
 * @param tables    访问的表
 * @param columns   列定义
 * @param rows      行数据
 * @param rowCount  返回行数
 * @param truncated 是否截断
 * @param durationMs 耗时
 */
public record ExecuteResponse(long turnId, String sql, List<String> tables,
                              List<QueryResult.ColumnInfo> columns, List<Map<String, Object>> rows,
                              int rowCount, boolean truncated, long durationMs) {
}
