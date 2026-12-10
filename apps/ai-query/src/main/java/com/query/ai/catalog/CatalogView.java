package com.query.ai.catalog;

import java.util.List;

/**
 * 一个数据源当前可见的目录与语义层。
 */
public record CatalogView(List<TableMeta> tables, List<MetricMeta> metrics,
                          List<DimensionMeta> dimensions, List<JoinHintMeta> joinHints) {
}
