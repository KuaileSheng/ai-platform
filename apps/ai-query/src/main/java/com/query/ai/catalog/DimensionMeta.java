package com.query.ai.catalog;

import java.util.List;

/**
 * 维度元数据。
 *
 * @param id          主键
 * @param code        维度编码
 * @param name        维度名
 * @param columnRef   维度对应的表.列
 * @param description 说明
 * @param synonyms    同义词
 */
public record DimensionMeta(long id, String code, String name, String columnRef,
                            String description, List<String> synonyms) {
}
