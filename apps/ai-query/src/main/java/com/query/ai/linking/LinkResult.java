package com.query.ai.linking;

import com.query.ai.catalog.DimensionMeta;
import com.query.ai.catalog.JoinHintMeta;
import com.query.ai.catalog.MetricMeta;
import com.query.ai.catalog.TableMeta;

import java.util.List;

/**
 * Schema Linking 结果：模型生成 SQL 前应该看到的上下文。
 *
 * @param question         原始问题
 * @param tables           选中的表及裁剪后的列
 * @param metrics          命中的指标
 * @param dimensions       命中的维度
 * @param joinHints        选中表之间的 JOIN 路径
 * @param confidence       HIGH / MEDIUM / LOW
 * @param ambiguityReasons 需要澄清或注意的歧义
 * @param reason           命中原因，便于调试和演示
 */
public record LinkResult(String question, List<TableMeta> tables, List<MetricMeta> metrics,
                         List<DimensionMeta> dimensions, List<JoinHintMeta> joinHints,
                         String confidence, List<String> ambiguityReasons, String reason) {
}
