package com.query.ai.execute;

import java.util.List;
import java.util.Map;

/**
 * 只读查询结果。
 *
 * @param columns   列定义
 * @param rows      返回行，已按上限截断
 * @param fetchedRows 实际拉取到的行数
 * @param truncated 是否因返回上限被截断
 */
public record QueryResult(List<ColumnInfo> columns, List<Map<String, Object>> rows,
                          int fetchedRows, boolean truncated) {

    /**
     * 列名与数据库类型。
     */
    public record ColumnInfo(String name, String type) {
    }
}
