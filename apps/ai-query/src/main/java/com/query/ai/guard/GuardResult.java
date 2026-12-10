package com.query.ai.guard;

import java.util.List;

/**
 * 通过护栏后的 SQL 与访问对象。
 *
 * @param sql       实际执行的 SQL
 * @param tables    访问的表，统一为小写 schema.table
 * @param functions 使用的函数，统一为小写
 * @param columns   引用的列名，统一为小写
 */
public record GuardResult(String sql, List<String> tables, List<String> functions,
                          List<String> columns) {
}
