package com.query.ai.catalog;

import java.util.List;

/**
 * 表元数据。
 *
 * @param id             aq_table_meta 主键
 * @param schema         schema
 * @param table          物理表名
 * @param displayName    业务名
 * @param description    表注释
 * @param rowScopeColumn 行级权限列，例如 factory_id
 * @param columns        列元数据
 */
public record TableMeta(long id, String schema, String table, String displayName,
                        String description, String rowScopeColumn, List<ColumnMeta> columns) {

    /**
     * 物理全名 schema.table。
     */
    public String qualifiedName() {
        return schema + "." + table;
    }
}
