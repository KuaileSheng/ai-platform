package com.query.ai.service;

import com.query.ai.audit.QueryTurnService;
import com.query.ai.catalog.CatalogService;
import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import com.query.ai.execute.QueryResult;
import com.query.ai.execute.ReadOnlyQueryExecutor;
import com.query.ai.guard.GuardResult;
import com.query.ai.guard.SqlGuard;
import com.query.ai.rowscope.RowScopeProvider;
import com.query.ai.web.ExecuteRequest;
import com.query.ai.web.ExecuteResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * 取数编排（M1 版本：手写 SQL）。
 *
 * <p>顺序固定：数据源 → 护栏 → 行级 scope → 只读执行 → 审计。
 * 后续 M3 会把“手写 SQL”替换为“模型生成 SQL”，但护栏、执行器和审计顺序不变。</p>
 */
@Service
public class QueryService {

    private static final Logger log = LoggerFactory.getLogger(QueryService.class);

    private final QueryProperties properties;

    private final SqlGuard sqlGuard;

    private final RowScopeProvider rowScopeProvider;

    private final ReadOnlyQueryExecutor executor;

    private final QueryTurnService audit;

    private final CatalogService catalogService;

    public QueryService(QueryProperties properties, SqlGuard sqlGuard,
                        RowScopeProvider rowScopeProvider, ReadOnlyQueryExecutor executor,
                        QueryTurnService audit, CatalogService catalogService) {
        this.properties = properties;
        this.sqlGuard = sqlGuard;
        this.rowScopeProvider = rowScopeProvider;
        this.executor = executor;
        this.audit = audit;
        this.catalogService = catalogService;
    }

    /**
     * 执行一次取数请求。
     */
    public ExecuteResponse execute(String username, ExecuteRequest request) {
        long start = System.currentTimeMillis();
        QueryProperties.Datasource datasource = resolveDatasource(request.datasourceCode());
        long sessionId = audit.createSession(username, request.datasourceCode(), request.question());
        GuardResult guard = null;
        String scope = "";
        try {
            Set<String> allowedTables = catalogService.allowedTableNames(request.datasourceCode());
            if (allowedTables.isEmpty()) {
                throw new QueryException("CATALOG_NOT_READY", "guard",
                        "目录为空，请先同步 Catalog 再执行查询");
            }
            Set<String> allowedColumns = catalogService.allowedColumnNames(request.datasourceCode());
            // 先解析 scope，确保即使后续护栏拒绝，审计也能记录用户实际可见范围。
            scope = rowScopeProvider.resolveFactoryScope(username, request.datasourceCode());
            guard = sqlGuard.check(request.sql(), datasource.schemaSet(), allowedTables,
                    allowedColumns, catalogService.allColumnNames(request.datasourceCode()));
            log.info("取数请求 user={} datasource={} scope={}", username, request.datasourceCode(), scope);
            ReadOnlyQueryExecutor.Limits limits = limits(datasource, request.maxRows());
            QueryResult result = executor.execute(request.datasourceCode(), guard.sql(), scope, limits);
            long duration = System.currentTimeMillis() - start;
            long turnId = audit.record(username, sessionId, request.datasourceCode(),
                    request.question(), guard.sql(), guard.tables(), scope,
                    result.rows().size(), result.truncated(), duration, "SUCCESS", null, null);
            return new ExecuteResponse(turnId, guard.sql(), guard.tables(), result.columns(),
                    result.rows(), result.rows().size(), result.truncated(), duration);
        } catch (QueryException exception) {
            long duration = System.currentTimeMillis() - start;
            audit.record(username, sessionId, request.datasourceCode(), request.question(),
                    guard == null ? request.sql() : guard.sql(),
                    guard == null ? List.of() : guard.tables(), scope,
                    0, false, duration, "FAILED", exception.getCode(), exception.getStage());
            throw exception;
        }
    }

    private QueryProperties.Datasource resolveDatasource(String code) {
        try {
            return properties.requireDatasource(code);
        } catch (IllegalArgumentException exception) {
            throw new QueryException("DATASOURCE_NOT_FOUND", "input", exception.getMessage());
        }
    }

    private ReadOnlyQueryExecutor.Limits limits(QueryProperties.Datasource datasource, Integer maxRows) {
        QueryProperties.Query query = properties.getQuery();
        int maxReturnRows = datasource.getMaxReturnRows() > 0
                ? datasource.getMaxReturnRows() : query.getMaxReturnRows();
        if (maxRows != null && maxRows > 0) {
            maxReturnRows = Math.min(maxReturnRows, maxRows);
        }
        int maxScanRows = datasource.getMaxScanRows() > 0
                ? datasource.getMaxScanRows() : query.getMaxScanRows();
        int timeout = datasource.getQueryTimeoutSeconds() > 0
                ? datasource.getQueryTimeoutSeconds() : query.getQueryTimeoutSeconds();
        return new ReadOnlyQueryExecutor.Limits(maxReturnRows, maxScanRows, timeout);
    }
}
