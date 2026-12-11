package com.query.ai.catalog;

import com.query.ai.config.QueryProperties;
import com.query.ai.datasource.DataSourceRegistry;
import com.query.ai.error.QueryException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 目录与语义层服务。
 *
 * <p>Catalog 从查询库的 pg_catalog 读取表/列注释，写入元数据库的 aq_table_meta /
 * aq_column_meta；语义层（指标、维度、JOIN 图）由 aq_metric / aq_dimension /
 * aq_join_hint 提供。同步只覆盖表/列的技术信息，人工维护的业务名与同义词不会被覆盖。</p>
 */
@Service
public class CatalogService {

    private final JdbcTemplate metadataJdbc;

    private final DataSourceRegistry dataSourceRegistry;

    private final QueryProperties properties;

    public CatalogService(JdbcTemplate metadataJdbc, DataSourceRegistry dataSourceRegistry,
                          QueryProperties properties) {
        this.metadataJdbc = metadataJdbc;
        this.dataSourceRegistry = dataSourceRegistry;
        this.properties = properties;
    }

    /**
     * 同步数据源的表/列元数据。
     */
    @Transactional
    public CatalogSyncResult sync(String datasourceCode) {
        QueryProperties.Datasource datasource;
        try {
            datasource = properties.requireDatasource(datasourceCode);
        } catch (IllegalArgumentException exception) {
            throw new QueryException("DATASOURCE_NOT_FOUND", "catalog", exception.getMessage());
        }
        Long datasourceId = datasourceId(datasourceCode);
        JdbcTemplate queryJdbc = dataSourceRegistry.require(datasourceCode);
        Set<String> schemas = datasource.schemaSet();
        if (schemas.isEmpty()) {
            throw new QueryException("DATASOURCE_SCHEMA_EMPTY", "catalog",
                    "数据源没有配置允许的 schema");
        }

        int tableCount = 0;
        int columnCount = 0;
        for (String schema : schemas) {
            List<Map<String, Object>> tables = queryJdbc.queryForList("""
                    select n.nspname as schema_name,
                           c.relname as table_name,
                           coalesce(obj_description(c.oid, 'pg_class'), '') as description
                      from pg_class c
                      join pg_namespace n on n.oid = c.relnamespace
                     where n.nspname = ?
                       and c.relkind in ('r', 'p', 'v', 'm')
                     order by c.relname
                    """, schema);
            for (Map<String, Object> table : tables) {
                String tableName = String.valueOf(table.get("table_name"));
                String description = String.valueOf(table.get("description"));
                Long tableId = metadataJdbc.queryForObject("""
                                insert into aq_table_meta
                                    (datasource_id, schema_name, table_name, description, synced_at)
                                values (?, ?, ?, ?, now())
                                on conflict (datasource_id, schema_name, table_name)
                                do update set description = excluded.description,
                                              synced_at = now()
                                returning id
                                """, Long.class, datasourceId, schema, tableName, description);
                if (tableId == null) {
                    continue;
                }
                tableCount++;

                List<Map<String, Object>> columns = queryJdbc.queryForList("""
                        select a.attname as column_name,
                               format_type(a.atttypid, a.atttypmod) as data_type,
                               coalesce(col_description(a.attrelid, a.attnum), '') as description
                          from pg_attribute a
                          join pg_class c on c.oid = a.attrelid
                          join pg_namespace n on n.oid = c.relnamespace
                         where n.nspname = ? and c.relname = ?
                           and a.attnum > 0 and not a.attisdropped
                         order by a.attnum
                        """, schema, tableName);
                boolean hasFactoryColumn = false;
                for (Map<String, Object> column : columns) {
                    String columnName = String.valueOf(column.get("column_name"));
                    metadataJdbc.update("""
                                    insert into aq_column_meta
                                        (table_id, column_name, data_type, description)
                                    values (?, ?, ?, ?)
                                    on conflict (table_id, column_name)
                                    do update set data_type = excluded.data_type,
                                                  description = excluded.description
                                    """, tableId, columnName,
                            String.valueOf(column.get("data_type")),
                            String.valueOf(column.get("description")));
                    columnCount++;
                    if ("factory_id".equalsIgnoreCase(columnName)) {
                        hasFactoryColumn = true;
                    }
                }
                // 只在检测到行级权限列时写入，避免每次同步覆盖人工配置。
                if (hasFactoryColumn) {
                    metadataJdbc.update("update aq_table_meta set row_scope_column = ? where id = ?",
                            "factory_id", tableId);
                }
            }
        }
        return new CatalogSyncResult(tableCount, columnCount);
    }

    /**
     * 加载一个数据源的完整目录。
     */
    public CatalogView load(String datasourceCode) {
        datasourceId(datasourceCode);
        List<Map<String, Object>> tableRows = metadataJdbc.queryForList("""
                select t.id, t.schema_name, t.table_name, t.display_name,
                       t.description, t.row_scope_column
                  from aq_table_meta t
                  join aq_datasource d on d.id = t.datasource_id
                 where d.code = ? and d.enabled and t.enabled
                   and t.sensitivity <> 'SECRET'
                 order by t.schema_name, t.table_name
                """, datasourceCode);

        Map<Long, List<ColumnMeta>> columnsByTable = new LinkedHashMap<>();
        metadataJdbc.query("""
                        select c.table_id, c.column_name, c.display_name, c.data_type,
                               c.description, c.synonyms
                          from aq_column_meta c
                          join aq_table_meta t on t.id = c.table_id
                          join aq_datasource d on d.id = t.datasource_id
                         where d.code = ? and d.enabled and c.enabled and t.enabled
                           and t.sensitivity <> 'SECRET' and not c.is_pii
                         order by c.table_id, c.id
                        """, rs -> {
                    long tableId = rs.getLong("table_id");
                    columnsByTable.computeIfAbsent(tableId, key -> new ArrayList<>())
                            .add(new ColumnMeta(
                                    rs.getString("column_name"),
                                    rs.getString("display_name"),
                                    rs.getString("data_type"),
                                    rs.getString("description"),
                                    splitList(rs.getString("synonyms"))));
                }, datasourceCode);

        List<TableMeta> tables = new ArrayList<>();
        for (Map<String, Object> row : tableRows) {
            long id = ((Number) row.get("id")).longValue();
            tables.add(new TableMeta(
                    id,
                    String.valueOf(row.get("schema_name")),
                    String.valueOf(row.get("table_name")),
                    nullable(row.get("display_name")),
                    nullable(row.get("description")),
                    nullable(row.get("row_scope_column")),
                    List.copyOf(columnsByTable.getOrDefault(id, List.of()))));
        }

        Map<Long, List<String>> metricSynonyms = new LinkedHashMap<>();
        metadataJdbc.query("""
                        select s.metric_id, s.synonym
                          from aq_metric_synonym s
                          join aq_metric m on m.id = s.metric_id
                          join aq_datasource d on d.id = m.datasource_id
                         where d.code = ? and d.enabled and m.enabled
                         order by s.metric_id, s.synonym
                        """, rs -> {
                    metricSynonyms.computeIfAbsent(rs.getLong("metric_id"), key -> new ArrayList<>())
                            .add(rs.getString("synonym"));
                }, datasourceCode);

        List<MetricMeta> metrics = metadataJdbc.query("""
                        select m.id, m.code, m.name, m.description, m.expression, m.base_table,
                               m.grain, m.default_time_column, m.unit, m.additive, m.version
                          from aq_metric m
                          join aq_datasource d on d.id = m.datasource_id
                         where d.code = ? and d.enabled and m.enabled
                         order by m.id
                        """, (rs, rowNum) -> new MetricMeta(
                        rs.getLong("id"),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getString("description"),
                        rs.getString("expression"),
                        rs.getString("base_table"),
                        rs.getString("grain"),
                        rs.getString("default_time_column"),
                        rs.getString("unit"),
                        rs.getBoolean("additive"),
                        rs.getInt("version"),
                        List.copyOf(metricSynonyms.getOrDefault(rs.getLong("id"), List.of()))),
                datasourceCode);

        List<DimensionMeta> dimensions = metadataJdbc.query("""
                        select x.id, x.code, x.name, x.column_ref, x.description, x.synonyms
                          from aq_dimension x
                          join aq_datasource d on d.id = x.datasource_id
                         where d.code = ? and d.enabled and x.enabled
                         order by x.id
                        """, (rs, rowNum) -> new DimensionMeta(
                        rs.getLong("id"),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getString("column_ref"),
                        rs.getString("description"),
                        splitList(rs.getString("synonyms"))),
                datasourceCode);

        List<JoinHintMeta> joinHints = metadataJdbc.query("""
                        select j.left_table, j.right_table, j.join_condition, j.cardinality, j.description
                          from aq_join_hint j
                          join aq_datasource d on d.id = j.datasource_id
                         where d.code = ? and d.enabled and j.enabled
                         order by j.id
                        """, (rs, rowNum) -> new JoinHintMeta(
                        rs.getString("left_table"),
                        rs.getString("right_table"),
                        rs.getString("join_condition"),
                        rs.getString("cardinality"),
                        rs.getString("description")),
                datasourceCode);

        return new CatalogView(List.copyOf(tables), List.copyOf(metrics),
                List.copyOf(dimensions), List.copyOf(joinHints));
    }

    /**
     * 按关键字过滤目录；空关键字返回全量。
     */
    public CatalogView filter(CatalogView catalog, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return catalog;
        }
        String text = keyword.trim().toLowerCase(Locale.ROOT);
        List<MetricMeta> metrics = catalog.metrics().stream()
                .filter(metric -> contains(text, metric.code(), metric.name(), metric.description())
                        || metric.synonyms().stream().anyMatch(item -> contains(text, item)))
                .toList();
        List<DimensionMeta> dimensions = catalog.dimensions().stream()
                .filter(dimension -> contains(text, dimension.code(), dimension.name(),
                        dimension.description())
                        || dimension.synonyms().stream().anyMatch(item -> contains(text, item)))
                .toList();

        // 关键字命中指标/维度时，把它依赖的表也带出来，用户才能看到“良率”落在哪张表。
        Set<String> tableNames = new LinkedHashSet<>();
        metrics.forEach(metric -> {
            if (metric.baseTable() != null) {
                tableNames.add(metric.baseTable());
            }
        });
        dimensions.forEach(dimension -> tableNames.add(tableOf(dimension.columnRef())));

        List<TableMeta> tables = catalog.tables().stream()
                .filter(table -> tableNames.contains(table.qualifiedName())
                        || tableMatches(text, table))
                .toList();
        tables.forEach(table -> tableNames.add(table.qualifiedName()));

        List<JoinHintMeta> joinHints = catalog.joinHints().stream()
                .filter(hint -> tableNames.contains(hint.leftTable())
                        && tableNames.contains(hint.rightTable()))
                .toList();
        return new CatalogView(tables, metrics, dimensions, joinHints);
    }

    /**
     * 当前数据源可见的列名（非 PII、非 SECRET 表），供 SQL 护栏做列白名单校验。
     *
     * <p>按裸列名匹配，属于粗粒度防线；它挡不住“同名安全列”掩盖敏感列的情况，
     * 真正的字段级权限仍应由数据库列权限或脱敏视图保证。</p>
     */
    public Set<String> allowedColumnNames(String datasourceCode) {
        datasourceId(datasourceCode);
        List<String> names = metadataJdbc.queryForList("""
                select c.column_name
                  from aq_column_meta c
                  join aq_table_meta t on t.id = c.table_id
                  join aq_datasource d on d.id = t.datasource_id
                 where d.code = ? and d.enabled
                   and c.enabled and t.enabled
                   and t.sensitivity <> 'SECRET'
                   and not c.is_pii
                """, String.class, datasourceCode);
        Set<String> result = new LinkedHashSet<>();
        names.forEach(name -> result.add(name.toLowerCase(Locale.ROOT)));
        return result;
    }

    /**
     * 当前数据源所有可见物理列名（包含 PII），用于区分“SELECT 别名”和真实列。
     */
    public Set<String> allColumnNames(String datasourceCode) {
        datasourceId(datasourceCode);
        List<String> names = metadataJdbc.queryForList("""
                select c.column_name
                  from aq_column_meta c
                  join aq_table_meta t on t.id = c.table_id
                  join aq_datasource d on d.id = t.datasource_id
                 where d.code = ? and d.enabled
                   and c.enabled and t.enabled
                   and t.sensitivity <> 'SECRET'
                """, String.class, datasourceCode);
        Set<String> result = new LinkedHashSet<>();
        names.forEach(name -> result.add(name.toLowerCase(Locale.ROOT)));
        return result;
    }

    /**
     * 当前数据源已登记、启用且非 SECRET 的表名，供 SQL 护栏做表白名单校验。
     */
    public Set<String> allowedTableNames(String datasourceCode) {
        datasourceId(datasourceCode);
        List<String> names = metadataJdbc.queryForList("""
                select t.schema_name || '.' || t.table_name
                  from aq_table_meta t
                  join aq_datasource d on d.id = t.datasource_id
                 where d.code = ? and d.enabled and t.enabled
                   and t.sensitivity <> 'SECRET'
                """, String.class, datasourceCode);
        Set<String> result = new LinkedHashSet<>();
        names.forEach(name -> result.add(name.toLowerCase(Locale.ROOT)));
        return result;
    }

    private Long datasourceId(String datasourceCode) {
        try {
            return metadataJdbc.queryForObject(
                    "select id from aq_datasource where code = ? and enabled",
                    Long.class, datasourceCode);
        } catch (EmptyResultDataAccessException exception) {
            throw new QueryException("DATASOURCE_NOT_FOUND", "input",
                    "数据源不存在、未配置或已停用：" + datasourceCode);
        }
    }

    private static boolean tableMatches(String text, TableMeta table) {
        if (contains(text, table.table(), table.displayName(), table.description())) {
            return true;
        }
        return table.columns().stream().anyMatch(column ->
                (table.rowScopeColumn() == null
                        || !table.rowScopeColumn().equalsIgnoreCase(column.name()))
                        && (contains(text, column.name(), column.displayName(), column.description())
                        || column.synonyms().stream().anyMatch(item -> contains(text, item))));
    }

    private static String tableOf(String columnRef) {
        if (columnRef == null) {
            return "";
        }
        int dot = columnRef.lastIndexOf('.');
        return dot < 0 ? "" : columnRef.substring(0, dot);
    }

    private static boolean contains(String text, String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()
                    && value.toLowerCase(Locale.ROOT).contains(text)) {
                return true;
            }
        }
        return false;
    }

    private static String nullable(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    static List<String> splitList(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return Arrays.stream(text.split("[,，]"))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }
}
