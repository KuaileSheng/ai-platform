package com.query.ai.catalog;

import java.util.List;

/**
 * 指标元数据。
 *
 * @param id                 aq_metric 主键
 * @param code               指标编码
 * @param name               指标名
 * @param description        说明
 * @param expression         SQL 聚合表达式
 * @param baseTable          依赖的主事实表
 * @param grain              粒度
 * @param defaultTimeColumn  默认时间列
 * @param unit               单位
 * @param additive           是否可加
 * @param version            口径版本
 * @param synonyms           同义词
 */
public record MetricMeta(long id, String code, String name, String description, String expression,
                         String baseTable, String grain, String defaultTimeColumn, String unit,
                         boolean additive, int version, List<String> synonyms) {
}
