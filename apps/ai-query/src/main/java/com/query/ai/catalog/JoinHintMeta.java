package com.query.ai.catalog;

/**
 * JOIN 图的一条边。
 *
 * @param leftTable     左表
 * @param rightTable    右表
 * @param joinCondition 连接条件
 * @param cardinality   基数
 * @param description   说明
 */
public record JoinHintMeta(String leftTable, String rightTable, String joinCondition,
                           String cardinality, String description) {
}
