package com.query.ai.web;

import com.platform.ai.api.AiCurrentUserProvider;
import com.query.ai.catalog.CatalogService;
import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import com.query.ai.datasource.DataSourceRegistry;
import com.query.ai.guard.GuardResult;
import com.query.ai.guard.SqlGuard;
import com.query.ai.service.QueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * M1 取数接口：手写 SQL 调试、数据源列表、SQL 护栏预览。
 *
 * <p>自然语言接口在 M3 增加；这里先让“护栏 → 只读执行 → 审计”链路可独立验证。</p>
 */
@RestController
@RequestMapping("/api/query")
public class QueryController {

    private final QueryService queryService;

    private final DataSourceRegistry dataSourceRegistry;

    private final QueryProperties properties;

    private final SqlGuard sqlGuard;

    private final AiCurrentUserProvider currentUserProvider;

    private final CatalogService catalogService;

    public QueryController(QueryService queryService, DataSourceRegistry dataSourceRegistry,
                           QueryProperties properties, SqlGuard sqlGuard,
                           AiCurrentUserProvider currentUserProvider, CatalogService catalogService) {
        this.queryService = queryService;
        this.dataSourceRegistry = dataSourceRegistry;
        this.properties = properties;
        this.sqlGuard = sqlGuard;
        this.currentUserProvider = currentUserProvider;
        this.catalogService = catalogService;
    }

    /**
     * 执行一条手写 SQL；仍完整走护栏、scope 和只读执行器。
     */
    @PostMapping("/execute")
    public ExecuteResponse execute(@RequestBody ExecuteRequest request) {
        requireAdmin();
        return queryService.execute(currentUserProvider.currentUsername(), request);
    }

    /**
     * 只做 SQL 护栏预览，不执行；仅管理员调试用。
     */
    @PostMapping("/validate")
    public Map<String, Object> validate(@RequestBody ExecuteRequest request) {
        requireAdmin();
        QueryProperties.Datasource datasource;
        try {
            datasource = properties.requireDatasource(request.datasourceCode());
        } catch (IllegalArgumentException exception) {
            throw new QueryException("DATASOURCE_NOT_FOUND", "input", exception.getMessage());
        }
        var allowedTables = catalogService.allowedTableNames(request.datasourceCode());
        if (allowedTables.isEmpty()) {
            throw new QueryException("CATALOG_NOT_READY", "guard",
                    "目录为空，请先同步 Catalog 再校验 SQL");
        }
        GuardResult result = sqlGuard.check(request.sql(), datasource.schemaSet(), allowedTables,
                catalogService.allowedColumnNames(request.datasourceCode()),
                catalogService.allColumnNames(request.datasourceCode()));
        return Map.of(
                "sql", result.sql(),
                "tables", result.tables(),
                "functions", result.functions());
    }

    /**
     * 已配置的只读数据源，不返回密码。
     */
    @GetMapping("/datasources")
    public List<Map<String, Object>> datasources() {
        return dataSourceRegistry.describe();
    }

    private void requireAdmin() {
        if (!currentUserProvider.isAdministrator()) {
            throw new QueryException("FORBIDDEN", "auth", "仅管理员可使用原始 SQL 调试接口");
        }
    }
}
