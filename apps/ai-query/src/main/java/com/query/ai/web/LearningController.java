package com.query.ai.web;

import com.query.ai.catalog.CatalogService;
import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import com.query.ai.guard.GuardResult;
import com.query.ai.guard.SqlGuard;
import com.query.ai.linking.LinkResult;
import com.query.ai.linking.SchemaLinker;
import com.query.ai.nlsql.PromptBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 学习中心接口。
 *
 * <p>只做观察和静态校验，不执行用户 SQL；取数实验走普通 /api/query/ask 或 /stream。</p>
 */
@RestController
@RequestMapping("/api/learning")
public class LearningController {

    private final JdbcTemplate metadataJdbc;

    private final CatalogService catalogService;

    private final SqlGuard sqlGuard;

    private final SchemaLinker schemaLinker;

    private final PromptBuilder promptBuilder;

    private final QueryProperties properties;

    public LearningController(JdbcTemplate metadataJdbc, CatalogService catalogService,
                              SqlGuard sqlGuard, SchemaLinker schemaLinker,
                              PromptBuilder promptBuilder, QueryProperties properties) {
        this.metadataJdbc = metadataJdbc;
        this.catalogService = catalogService;
        this.sqlGuard = sqlGuard;
        this.schemaLinker = schemaLinker;
        this.promptBuilder = promptBuilder;
        this.properties = properties;
    }

    /**
     * 学习中心运行时快照：实现里程碑、目录规模、最近一次评测。
     */
    @GetMapping("/overview")
    public Map<String, Object> overview() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("milestones", List.of(
                Map.of("code", "M0", "title", "失败模式与演示数据"),
                Map.of("code", "M1", "title", "护栏、只读执行、RLS、审计"),
                Map.of("code", "M2", "title", "Catalog、语义层、Schema Linking"),
                Map.of("code", "M3", "title", "NL2SQL 生成与自纠错"),
                Map.of("code", "M4", "title", "SSE 与取数前端"),
                Map.of("code", "M5", "title", "多轮会话与图表"),
                Map.of("code", "M7", "title", "评测运行器")));
        result.put("catalog", Map.of(
                "tables", count("select count(*) from aq_table_meta where enabled"),
                "columns", count("select count(*) from aq_column_meta where enabled"),
                "metrics", count("select count(*) from aq_metric where enabled"),
                "dimensions", count("select count(*) from aq_dimension where enabled")));
        result.put("referenceDate", properties.getQuery().getReferenceDate());
        result.put("timezone", properties.getQuery().getTimezone());
        result.put("limits", Map.of(
                "maxReturnRows", properties.getQuery().getMaxReturnRows(),
                "maxScanRows", properties.getQuery().getMaxScanRows(),
                "queryTimeoutSeconds", properties.getQuery().getQueryTimeoutSeconds()));
        List<Map<String, Object>> evalRuns = metadataJdbc.queryForList("""
                select id, total, passed, failed, started_at, finished_at
                  from aq_eval_run
                 order by id desc
                 limit 1
                """);
        result.put("lastEval", evalRuns.isEmpty() ? null : evalRuns.getFirst());
        return result;
    }

    /**
     * SQL 守卫练习：只做静态检查，不执行 SQL。
     */
    @PostMapping("/guard-check")
    public Map<String, Object> guardCheck(@RequestBody GuardCheckRequest request) {
        String datasourceCode = request.datasourceCode() == null || request.datasourceCode().isBlank()
                ? "demo" : request.datasourceCode();
        QueryProperties.Datasource datasource = properties.requireDatasource(datasourceCode);
        Set<String> allowedTables = catalogService.allowedTableNames(datasourceCode);
        Set<String> allowedColumns = catalogService.allowedColumnNames(datasourceCode);
        Set<String> knownColumns = catalogService.allColumnNames(datasourceCode);
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            GuardResult guard = sqlGuard.check(request.sql(), datasource.schemaSet(),
                    allowedTables, allowedColumns, knownColumns);
            result.put("allowed", true);
            result.put("tables", guard.tables());
            result.put("columns", guard.columns());
            result.put("functions", guard.functions());
            result.put("message", "通过护栏；真实执行还会经过 EXPLAIN、只读事务和 RLS。");
        } catch (QueryException exception) {
            result.put("allowed", false);
            result.put("errorCode", exception.getCode());
            result.put("message", exception.getMessage());
            result.put("stage", exception.getStage());
        }
        return result;
    }

    /**
     * Schema Linking 摘要：只返回表/指标/维度名称，不返回完整列元数据。
     */
    @PostMapping("/link-summary")
    public Map<String, Object> linkSummary(@RequestBody LinkRequest request) {
        LinkResult link = schemaLinker.link(
                request.datasourceCode() == null ? "demo" : request.datasourceCode(),
                request.question());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tables", link.tables().stream().map(table -> table.qualifiedName()).toList());
        result.put("metrics", link.metrics().stream().map(metric -> metric.name()).toList());
        result.put("dimensions", link.dimensions().stream().map(dimension -> dimension.name()).toList());
        result.put("confidence", link.confidence());
        result.put("ambiguityReasons", link.ambiguityReasons());
        result.put("reason", link.reason());
        return result;
    }

    /**
     * Prompt 预览：帮助理解模型实际看到什么。
     */
    @PostMapping("/prompt-preview")
    public Map<String, Object> promptPreview(@RequestBody LinkRequest request) {
        LinkResult link = schemaLinker.link(
                request.datasourceCode() == null ? "demo" : request.datasourceCode(),
                request.question());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("system", promptBuilder.systemPrompt());
        result.put("user", promptBuilder.firstUserPrompt(link));
        return result;
    }

    private long count(String sql) {
        Long value = metadataJdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    public record GuardCheckRequest(String datasourceCode, String sql) {
    }

    public record LinkRequest(String datasourceCode, String question) {
    }
}
