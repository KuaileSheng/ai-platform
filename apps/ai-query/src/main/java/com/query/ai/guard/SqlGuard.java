package com.query.ai.guard;

import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.select.SelectItem;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * SQL 静态护栏。
 *
 * <p>这里是应用层的确定性检查：单条语句、只允许 SELECT/WITH、表必须带 schema 且在
 * 允许列表内、系统 schema 一律拒绝、函数必须命中白名单。任何一步失败都拒绝，
 * 绝不降级为“原样执行”。</p>
 *
 * <p>只读事务和数据库只读账号是第二、第三道防线；护栏不是唯一防线。</p>
 */
@Component
public class SqlGuard {

    private static final Set<String> SYSTEM_SCHEMAS = Set.of(
            "pg_catalog", "information_schema", "pg_toast");

    /**
     * 默认允许的聚合、窗口与纯计算函数。
     *
     * <p>采用失败关闭白名单：数据库函数内部可能读取系统目录或文件，
     * 不在清单里的函数一律拒绝。</p>
     */
    private static final Set<String> ALLOWED_FUNCTIONS = Set.of(
            "count", "sum", "avg", "min", "max", "string_agg", "bool_and", "bool_or", "array_agg",
            "row_number", "rank", "dense_rank", "ntile", "lag", "lead", "first_value", "last_value",
            "coalesce", "nullif", "greatest", "least",
            "lower", "upper", "trim", "ltrim", "rtrim", "btrim", "length", "char_length",
            "character_length", "substring", "substr", "left", "right", "concat", "concat_ws",
            "replace", "position", "strpos", "split_part", "lpad", "rpad",
            "abs", "ceil", "ceiling", "floor", "round", "trunc", "mod", "power", "sqrt", "sign",
            // 不放行 now()/current_date 等墙钟函数：时间语义必须由固定业务日期和语义层决定。
            "date_trunc", "date_part", "extract", "to_char", "age", "make_date",
            "cast");

    private final QueryProperties properties;

    public SqlGuard(QueryProperties properties) {
        this.properties = properties;
    }

    /**
     * 校验 SQL 并返回访问对象。
     *
     * @param sql             待执行 SQL
     * @param allowedSchemas  当前数据源允许的 schema
     * @return 通过后的 SQL 与访问对象
     */
    public GuardResult check(String sql, Set<String> allowedSchemas) {
        return check(sql, allowedSchemas, null, null, null);
    }

    public GuardResult check(String sql, Set<String> allowedSchemas, Set<String> allowedTables) {
        return check(sql, allowedSchemas, allowedTables, null, null);
    }

    public GuardResult check(String sql, Set<String> allowedSchemas, Set<String> allowedTables,
                             Set<String> allowedColumns) {
        return check(sql, allowedSchemas, allowedTables, allowedColumns, null);
    }

    /**
     * 校验 SQL 并返回访问对象。
     *
     * @param sql             待执行 SQL
     * @param allowedSchemas  当前数据源允许的 schema
     * @param allowedTables   已登记且可查的表；为 null 表示只校验 schema（兼容测试）
     * @param allowedColumns  已登记且非 PII 的列名；为 null 表示跳过列校验
     * @param knownColumns    全部可见物理列名（含 PII），用于区分别名与真实列
     * @return 通过后的 SQL 与访问对象
     */
    public GuardResult check(String sql, Set<String> allowedSchemas, Set<String> allowedTables,
                             Set<String> allowedColumns, Set<String> knownColumns) {
        if (sql == null || sql.isBlank()) {
            throw new QueryException("SQL_EMPTY", "guard", "SQL 不能为空");
        }
        if (sql.length() > properties.getQuery().getMaxSqlLength()) {
            throw new QueryException("SQL_TOO_LONG", "guard",
                    "SQL 长度不能超过 " + properties.getQuery().getMaxSqlLength() + " 个字符");
        }

        Statements statements;
        try {
            statements = CCJSqlParserUtil.parseStatements(sql);
        } catch (Exception exception) {
            throw new QueryException("SQL_PARSE_FAILED", "guard", "SQL 无法解析，请检查语法", true);
        }
        List<Statement> parsed = statements.getStatements();
        if (parsed.size() != 1) {
            throw new QueryException("SQL_MULTI_STATEMENT", "guard", "只允许执行单条语句");
        }

        Statement statement = parsed.getFirst();
        if (!(statement instanceof Select select)) {
            throw new QueryException("SQL_FORBIDDEN_STATEMENT", "guard",
                    "只允许 SELECT 查询，禁止写操作、DDL 和事务控制");
        }

        if (select.getForUpdateTables() != null && !select.getForUpdateTables().isEmpty()) {
            throw new QueryException("SQL_FORBIDDEN_STATEMENT", "guard", "禁止使用 FOR UPDATE/SHARE 锁定子句");
        }
        if (select.getForMode() != null) {
            throw new QueryException("SQL_FORBIDDEN_STATEMENT", "guard", "禁止使用 FOR UPDATE/SHARE 锁定子句");
        }
        if (select instanceof PlainSelect plainSelect) {
            if (plainSelect.getForUpdate() != null) {
                throw new QueryException("SQL_FORBIDDEN_STATEMENT", "guard", "禁止使用 FOR UPDATE/SHARE 锁定子句");
            }
            if (plainSelect.getIntoTables() != null && !plainSelect.getIntoTables().isEmpty()) {
                throw new QueryException("SQL_FORBIDDEN_STATEMENT", "guard", "禁止使用 SELECT INTO");
            }
        }

        Set<String> cteNames = cteNames(select);
        GuardTablesFinder finder = new GuardTablesFinder();
        Set<String> rawTables = finder.getTables(statement);
        List<String> tables = new ArrayList<>();
        for (String rawTable : rawTables) {
            String table = normalizeTable(rawTable);
            // 只有未限定的名字才可能是 CTE；带 schema 的同名对象必须继续走白名单和系统 schema 校验。
            if (table.indexOf('.') < 0 && cteNames.contains(table)) {
                continue;
            }
            checkTable(table, allowedSchemas);
            if (allowedTables != null && !allowedTables.contains(table)) {
                throw new QueryException("SQL_TABLE_DENIED", "guard",
                        "表不在已登记的可用目录中：" + table);
            }
            tables.add(table);
        }

        List<String> functions = new ArrayList<>(finder.functions());
        for (String function : functions) {
            if (!ALLOWED_FUNCTIONS.contains(function)) {
                throw new QueryException("SQL_FUNCTION_DENIED", "guard",
                        "函数不在允许清单内：" + function);
            }
        }

        List<String> columns = new ArrayList<>(finder.columns());
        if (allowedColumns != null) {
            for (String column : columns) {
                // 只有确认不是物理列的 SELECT 别名才跳过；同名真实列（例如敏感列）必须继续校验。
                if (knownColumns != null && finder.aliases().contains(column)
                        && !knownColumns.contains(column)) {
                    continue;
                }
                if (!allowedColumns.contains(column)) {
                    throw new QueryException("SQL_COLUMN_DENIED", "guard",
                            "列不在已登记的可用目录中或属于敏感列：" + column);
                }
            }
        }

        return new GuardResult(sql, List.copyOf(tables), List.copyOf(functions),
                List.copyOf(columns));
    }

    private void checkTable(String table, Set<String> allowedSchemas) {
        int dot = table.indexOf('.');
        if (dot <= 0 || dot != table.lastIndexOf('.') || dot == table.length() - 1) {
            throw new QueryException("SQL_TABLE_DENIED", "guard",
                    "表必须使用 schema.table 形式，且只能访问已登记的业务表：" + table);
        }
        String schema = table.substring(0, dot);
        if (isSystemSchema(schema)) {
            throw new QueryException("SQL_TABLE_DENIED", "guard", "禁止访问系统 schema：" + schema);
        }
        if (allowedSchemas == null || !allowedSchemas.contains(schema)) {
            throw new QueryException("SQL_TABLE_DENIED", "guard", "schema 不在允许范围：" + schema);
        }
    }

    /**
     * 归一化表名：# 去掉引号、转小写。
     */
    private String normalizeTable(String rawTable) {
        if (rawTable == null) {
            return "";
        }
        return rawTable.replace("\"", "")
                .replace("`", "")
                .replace("[", "")
                .replace("]", "")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private boolean isSystemSchema(String schema) {
        return SYSTEM_SCHEMAS.contains(schema)
                || schema.startsWith("pg_temp")
                || schema.startsWith("pg_toast_temp");
    }

    private Set<String> cteNames(Select select) {
        Set<String> names = new LinkedHashSet<>();
        if (select.getWithItemsList() == null) {
            return names;
        }
        for (WithItem<?> item : select.getWithItemsList()) {
            String alias = item.getUnquotedAliasName();
            if (alias != null && !alias.isBlank()) {
                names.add(alias.toLowerCase(Locale.ROOT));
            }
        }
        return names;
    }

    /**
     * 继承 TablesNamesFinder，在遍历表的同时收集函数名。
     */
    private static final class GuardTablesFinder extends TablesNamesFinder<Void> {

        private final Set<String> functions = new LinkedHashSet<>();

        private final Set<String> columns = new LinkedHashSet<>();

        private final Set<String> aliases = new LinkedHashSet<>();

        @Override
        public <S> Void visit(SelectItem<?> item, S context) {
            if (item.getAlias() != null && item.getAlias().getName() != null) {
                aliases.add(item.getAlias().getName().replace("\"", "").toLowerCase(Locale.ROOT));
            }
            return super.visit(item, context);
        }

        @Override
        public <S> Void visit(Function function, S context) {
            if (function.getName() != null) {
                functions.add(function.getName().toLowerCase(Locale.ROOT));
            }
            return super.visit(function, context);
        }

        @Override
        public <S> Void visit(Column column, S context) {
            if (column.getColumnName() != null) {
                columns.add(column.getColumnName().replace("\"", "").toLowerCase(Locale.ROOT));
            }
            return super.visit(column, context);
        }

        Set<String> functions() {
            return functions;
        }

        Set<String> columns() {
            return columns;
        }

        Set<String> aliases() {
            return aliases;
        }
    }
}
