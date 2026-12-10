package com.query.ai.catalog;

import java.util.List;

/**
 * 列元数据。
 *
 * @param name        物理列名
 * @param displayName 业务名，可人工维护
 * @param dataType    数据库类型
 * @param description 列注释
 * @param synonyms    同义词
 */
public record ColumnMeta(String name, String displayName, String dataType,
                         String description, List<String> synonyms) {
}
