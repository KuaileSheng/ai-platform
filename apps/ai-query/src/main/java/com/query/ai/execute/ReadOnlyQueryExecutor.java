package com.query.ai.execute;

import com.query.ai.config.QueryProperties;
import com.query.ai.datasource.DataSourceRegistry;
import com.query.ai.error.QueryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTransientConnectionException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 只读 SQL 执行器。
 *
 * <p>四层保护：</p>
 * <ol>
 *   <li>数据库只读账号 + 只读事务：即使护栏有 bug，写操作也会被数据库拒绝；</li>
 *   <li>单条 SELECT 已由 {@link com.query.ai.guard.SqlGuard} 校验；</li>
 *   <li>statement_timeout 限制慢查询；</li>
 *   <li>maxScanRows 拒绝超大结果集，maxReturnRows 截断并显式标记。</li>
 * </ol>
 *
 * <p>事务级 set_config('app.factory_ids', ..., true) 用于 PostgreSQL RLS；
 * 变量在事务结束时自动失效，不污染连接池。</p>
 */
@Component
public class ReadOnlyQueryExecutor {

    private static final Logger log = LoggerFactory.getLogger(ReadOnlyQueryExecutor.class);

    private static final int MIN_FETCH_SIZE = 50;

    private static final int MAX_FETCH_SIZE = 500;

    private final DataSourceRegistry dataSourceRegistry;

    private final QueryProperties properties;

    private final ObjectMapper objectMapper;

    public ReadOnlyQueryExecutor(DataSourceRegistry dataSourceRegistry, QueryProperties properties,
                                 ObjectMapper objectMapper) {
        this.dataSourceRegistry = dataSourceRegistry;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * 执行一条已通过护栏的 SELECT。
     *
     * @param datasourceCode 数据源编码
     * @param sql            已校验 SQL
     * @param scopeLiteral   事务级 factory id，逗号分隔；为空表示无授权
     * @param limits         本次查询的返回行数、扫描行数与超时
     * @return 查询结果
     */
    public QueryResult execute(String datasourceCode, String sql, String scopeLiteral, Limits limits) {
        JdbcTemplate template = dataSourceRegistry.require(datasourceCode);
        DataSource dataSource = template.getDataSource();
        if (dataSource == null) {
            throw new QueryException("DATASOURCE_UNAVAILABLE", "execute", "查询数据源不可用");
        }

        try (Connection connection = dataSource.getConnection()) {
            boolean wasReadOnly = connection.isReadOnly();
            boolean autoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                connection.setReadOnly(true);
                try (Statement statement = connection.createStatement()) {
                    // SET TRANSACTION 必须是事务内第一条语句；只读事务由数据库兜底拦截写操作。
                    statement.execute("set transaction read only");
                    statement.execute("set local statement_timeout = " + (limits.queryTimeoutSeconds() * 1000));
                }
                setFactoryScope(connection, scopeLiteral);
                if (properties.getQuery().isExplainPrecheck()) {
                    ensurePlanAcceptable(connection, sql, limits);
                }
                return runQuery(connection, sql, limits);
            } finally {
                try {
                    connection.rollback();
                } finally {
                    try {
                        if (!wasReadOnly) {
                            connection.setReadOnly(false);
                        }
                    } finally {
                        if (autoCommit) {
                            connection.setAutoCommit(true);
                        }
                    }
                }
            }
        } catch (QueryException exception) {
            throw exception;
        } catch (SQLException exception) {
            String sqlState = exception.getSQLState();
            log.warn("只读查询失败 datasource={} sqlState={} message={}",
                    datasourceCode, sqlState, exception.getMessage());
            if (exception instanceof SQLTransientConnectionException
                    || exception instanceof SQLNonTransientConnectionException
                    || (sqlState != null && (sqlState.startsWith("08")
                    || "28P01".equals(sqlState) || "28000".equals(sqlState) || "3D000".equals(sqlState)))) {
                throw new QueryException("DATASOURCE_UNAVAILABLE", "execute",
                        "查询数据源不可用，请检查连接配置或只读账号");
            }
            if ("57014".equals(sqlState)) {
                throw new QueryException("SQL_TIMEOUT", "execute", "查询超过时间限制，请缩小时间范围或增加过滤条件");
            }
            if ("42501".equals(sqlState)) {
                throw new QueryException("SQL_PERMISSION_DENIED", "execute", "查询账号没有访问该对象的权限");
            }
            throw new QueryException("SQL_EXECUTION_FAILED", "execute", "查询执行失败，请检查语句与对象权限");
        }
    }

    private void setFactoryScope(Connection connection, String scopeLiteral) throws SQLException {
        // 即使 scope 为空也显式设置空字符串，让 RLS 策略返回 0 行，而不是沿用连接池里的旧值。
        String value = scopeLiteral == null ? "" : scopeLiteral;
        try (PreparedStatement statement =
                     connection.prepareStatement("select set_config('app.factory_ids', ?, true)")) {
            statement.setString(1, value);
            statement.execute();
        }
    }

    /**
     * 用 EXPLAIN (FORMAT JSON) 预检计划行数与总成本，挡住“返回很少但扫描代价很高”的语句。
     * 预检失败默认 fail-closed；可在 aq.query.explain-fail-closed=false 时放行。
     */
    private void ensurePlanAcceptable(Connection connection, String sql, Limits limits) {
        QueryProperties.Query query = properties.getQuery();
        try (PreparedStatement statement =
                     connection.prepareStatement("explain (format json) " + sql)) {
            statement.setMaxRows(1);
            statement.setQueryTimeout(limits.queryTimeoutSeconds());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    handleExplainProblem(query, "执行计划为空");
                    return;
                }
                JsonNode root = objectMapper.readTree(resultSet.getString(1));
                double[] metrics = new double[2];
                collectPlanMetrics(root, metrics);
                if (metrics[1] == 0.0 && metrics[0] == 0.0) {
                    handleExplainProblem(query, "执行计划未解析出指标");
                    return;
                }
                if (metrics[0] > query.getMaxEstimatedRows()) {
                    throw new QueryException("SQL_SCAN_LIMIT", "execute",
                            "执行计划预计输出 " + Math.round(metrics[0]) + " 行，超过上限 "
                                    + query.getMaxEstimatedRows() + " 行，请增加过滤条件");
                }
                if (query.getMaxEstimatedCost() > 0
                        && metrics[1] > query.getMaxEstimatedCost()) {
                    throw new QueryException("SQL_SCAN_LIMIT", "execute",
                            "执行计划预估成本 " + formatNumber(metrics[1]) + "，超过上限 "
                                    + formatNumber(query.getMaxEstimatedCost()) + "，请缩小查询范围");
                }
            }
        } catch (QueryException exception) {
            throw exception;
        } catch (SQLException exception) {
            // SQL 本身写错（未知表/列、语法错）应该在 EXPLAIN 阶段暴露为可修复错误，
            // 而不是伪装成“预检故障”；否则自纠错永远不会触发。
            String sqlState = exception.getSQLState();
            if (isSqlGenerationError(sqlState)) {
                throw new QueryException("SQL_EXECUTION_FAILED", "execute",
                        "SQL 无法通过预检，请检查表名、列名和语法", true, exception);
            }
            if (query.isExplainFailClosed()) {
                throw new QueryException("SQL_EXPLAIN_FAILED", "execute",
                        "执行计划预检失败，已拒绝执行该查询", false, exception);
            }
            log.warn("执行计划预检失败，按 fail-open 继续执行：{}", exception.getMessage());
        } catch (Exception exception) {
            if (query.isExplainFailClosed()) {
                throw new QueryException("SQL_EXPLAIN_FAILED", "execute",
                        "执行计划预检失败，已拒绝执行该查询", false, exception);
            }
            log.warn("执行计划预检失败，按 fail-open 继续执行：{}", exception.getMessage());
        }
    }

    private boolean isSqlGenerationError(String sqlState) {
        return sqlState != null && (sqlState.startsWith("42") || sqlState.startsWith("3F"));
    }

    private String formatNumber(double value) {
        return value >= 1 ? String.valueOf(Math.round(value))
                : String.format(Locale.ROOT, "%.4f", value);
    }

    private void handleExplainProblem(QueryProperties.Query query, String reason) {
        if (query.isExplainFailClosed()) {
            throw new QueryException("SQL_EXPLAIN_FAILED", "execute",
                    "执行计划预检失败，已拒绝执行该查询：" + reason);
        }
        log.warn("执行计划预检未通过但按 fail-open 继续：{}", reason);
    }

    /**
     * 递归收集计划节点的最大 Plan Rows 与 Total Cost：metrics[0]=行数，metrics[1]=成本。
     */
    private void collectPlanMetrics(JsonNode node, double[] metrics) {
        if (node == null) {
            return;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                collectPlanMetrics(child, metrics);
            }
            return;
        }
        // 顶层对象被 "Plan" 包裹；"Plans" 数组里的子节点本身就是计划节点，没有 "Plan" 包裹。
        JsonNode plan = node.get("Plan");
        JsonNode planNode = plan != null && !plan.isNull() ? plan : node;
        JsonNode rows = planNode.get("Plan Rows");
        JsonNode cost = planNode.get("Total Cost");
        if (rows != null && rows.isNumber()) {
            metrics[0] = Math.max(metrics[0], rows.asDouble());
        }
        if (cost != null && cost.isNumber()) {
            metrics[1] = Math.max(metrics[1], cost.asDouble());
        }
        collectPlanMetrics(planNode.get("Plans"), metrics);
    }

    private QueryResult runQuery(Connection connection, String sql, Limits limits) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setMaxRows(limits.maxScanRows() + 1);
            statement.setQueryTimeout(limits.queryTimeoutSeconds());
            statement.setFetchSize(Math.min(
                    Math.max(MIN_FETCH_SIZE, limits.maxReturnRows() + 1), MAX_FETCH_SIZE));

            try (ResultSet resultSet = statement.executeQuery()) {
                return readResult(resultSet, limits);
            }
        }
    }

    private QueryResult readResult(ResultSet resultSet, Limits limits) throws SQLException {
        ResultSetMetaData metaData = resultSet.getMetaData();
        int columnCount = metaData.getColumnCount();
        List<QueryResult.ColumnInfo> columns = new ArrayList<>(columnCount);
        Set<String> labels = new LinkedHashSet<>(columnCount);
        for (int index = 1; index <= columnCount; index++) {
            String label = metaData.getColumnLabel(index);
            if (!labels.add(label)) {
                // 结果以列标签作为 JSON key，同名列会静默覆盖，直接拒绝。
                throw new QueryException("SQL_DUPLICATE_COLUMN", "execute",
                        "查询结果存在重复列名：" + label + "，请使用 AS 指定唯一别名");
            }
            columns.add(new QueryResult.ColumnInfo(label, metaData.getColumnTypeName(index)));
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        int fetchedRows = 0;
        while (resultSet.next()) {
            fetchedRows++;
            if (fetchedRows > limits.maxScanRows()) {
                throw new QueryException("RESULT_TOO_LARGE", "execute",
                        "查询结果超过 " + limits.maxScanRows() + " 行，请增加过滤条件或改用聚合查询");
            }
            if (rows.size() >= limits.maxReturnRows()) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>(columnCount);
            for (int index = 1; index <= columnCount; index++) {
                row.put(columns.get(index - 1).name(), normalize(resultSet.getObject(index)));
            }
            rows.add(row);
        }
        return new QueryResult(List.copyOf(columns), List.copyOf(rows), fetchedRows,
                fetchedRows > rows.size());
    }

    private Object normalize(Object value) {
        if (value == null || value instanceof Number || value instanceof Boolean
                || value instanceof String) {
            return value;
        }
        if (value instanceof byte[]) {
            return "<binary>";
        }
        return value.toString();
    }

    /**
     * 单次查询限制。
     */
    public record Limits(int maxReturnRows, int maxScanRows, int queryTimeoutSeconds) {
    }
}
