package com.query.ai.web;

import com.query.ai.catalog.DimensionMeta;
import com.query.ai.catalog.JoinHintMeta;
import com.query.ai.catalog.MetricMeta;
import com.query.ai.catalog.TableMeta;
import com.query.ai.execute.QueryResult;

import java.util.List;
import java.util.Map;

/**
 * 自然语言取数结果。
 *
 * @param sessionId             会话 id，多轮追问时回传
 * @param turnId                审计轮次
 * @param status                SUCCESS / CLARIFICATION
 * @param question              原始问题
 * @param sql                   实际执行的 SQL
 * @param explanation           模型给出的查询说明
 * @param assumptions           口径/时间假设
 * @param chart                 图表建议
 * @param tables                链接到的表
 * @param metrics               链接到的指标
 * @param dimensions            链接到的维度
 * @param joinHints             链接到的 JOIN 路径
 * @param confidence            Schema Linking 置信度
 * @param ambiguityReasons      歧义提示
 * @param columns               结果列
 * @param rows                  结果行
 * @param rowCount              返回行数
 * @param truncated             是否截断
 * @param clarificationQuestion 需要用户回答的问题
 * @param attempts              模型尝试次数
 * @param durationMs            总耗时
 */
public record NlQueryResponse(long sessionId, long turnId, String status, String question, String sql,
                              String explanation, List<String> assumptions,
                              Map<String, Object> chart, List<TableMeta> tables,
                              List<MetricMeta> metrics, List<DimensionMeta> dimensions,
                              List<JoinHintMeta> joinHints, String confidence,
                              List<String> ambiguityReasons,
                              List<QueryResult.ColumnInfo> columns,
                              List<Map<String, Object>> rows, int rowCount, boolean truncated,
                              String clarificationQuestion, int attempts, long durationMs) {
}
