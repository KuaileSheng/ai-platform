package com.query.ai.service;

import com.query.ai.audit.QueryTurnService;
import com.query.ai.catalog.CatalogService;
import com.query.ai.catalog.CatalogView;
import com.query.ai.catalog.JoinHintMeta;
import com.query.ai.catalog.TableMeta;
import com.query.ai.conversation.PreviousTurn;
import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import com.query.ai.execute.QueryResult;
import com.query.ai.execute.ReadOnlyQueryExecutor;
import com.query.ai.guard.GuardResult;
import com.query.ai.guard.SqlGuard;
import com.query.ai.linking.LinkResult;
import com.query.ai.linking.SchemaLinker;
import com.query.ai.nlsql.GeneratedSql;
import com.query.ai.nlsql.LlmClient;
import com.query.ai.nlsql.PromptBuilder;
import com.query.ai.nlsql.SqlResponseParser;
import com.query.ai.rowscope.RowScopeProvider;
import com.query.ai.web.NlQueryRequest;
import com.query.ai.web.NlQueryResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 自然语言取数编排（M3：单轮生成 + 有限自纠错）。
 *
 * <p>顺序固定：链接 → 生成 → 护栏 → 只读执行 → 审计。护栏与执行器复用 M1/M2，
 * 模型只负责“翻译”，不负责权限、限行和超时。</p>
 */
@Service
public class Nl2SqlService {

    private static final Logger log = LoggerFactory.getLogger(Nl2SqlService.class);

    private static final int MAX_QUESTION = 500;

    private final QueryProperties properties;

    private final SchemaLinker schemaLinker;

    private final CatalogService catalogService;

    private final PromptBuilder promptBuilder;

    private final LlmClient llmClient;

    private final SqlResponseParser responseParser;

    private final SqlGuard sqlGuard;

    private final RowScopeProvider rowScopeProvider;

    private final ReadOnlyQueryExecutor executor;

    private final QueryTurnService audit;

    public Nl2SqlService(QueryProperties properties, SchemaLinker schemaLinker,
                         CatalogService catalogService, PromptBuilder promptBuilder,
                         LlmClient llmClient, SqlResponseParser responseParser, SqlGuard sqlGuard,
                         RowScopeProvider rowScopeProvider, ReadOnlyQueryExecutor executor,
                         QueryTurnService audit) {
        this.properties = properties;
        this.schemaLinker = schemaLinker;
        this.catalogService = catalogService;
        this.promptBuilder = promptBuilder;
        this.llmClient = llmClient;
        this.responseParser = responseParser;
        this.sqlGuard = sqlGuard;
        this.rowScopeProvider = rowScopeProvider;
        this.executor = executor;
        this.audit = audit;
    }

    /**
     * 处理一轮自然语言取数（非流式）。
     */
    public NlQueryResponse ask(String username, NlQueryRequest request) {
        return execute(username, request, QueryEventSink.NOOP);
    }

    /**
     * 处理一轮自然语言取数，并把阶段事件推给 SSE。
     */
    public NlQueryResponse stream(String username, NlQueryRequest request, QueryEventSink sink) {
        return execute(username, request, sink);
    }

    private NlQueryResponse execute(String username, NlQueryRequest request, QueryEventSink sink) {
        long start = System.currentTimeMillis();
        String question = validateQuestion(request);
        String datasourceCode = request.datasourceCode();
        QueryProperties.Datasource datasource = resolveDatasource(datasourceCode);
        long sessionId = audit.ensureSession(username, datasourceCode, question, request.sessionId());
        List<PreviousTurn> history = audit.recentTurns(username, datasourceCode, sessionId);
        // 最近一轮即使是“澄清”也要带进 Prompt，否则用户回答“最近 30 天”时模型不知道在回答什么。
        PreviousTurn previous = history.isEmpty() ? null : history.getFirst();
        sink.event("session", Map.of(
                "sessionId", sessionId,
                "datasourceCode", datasourceCode,
                "question", question));
        LinkResult link = augment(schemaLinker.link(datasourceCode, question), previous,
                datasourceCode);
        sink.event("plan", planPayload(link));
        Set<String> allowedTables = catalogService.allowedTableNames(datasourceCode);
        if (allowedTables.isEmpty()) {
            throw new QueryException("CATALOG_NOT_READY", "guard",
                    "目录为空，请先同步 Catalog 再提问");
        }
        Set<String> allowedColumns = catalogService.allowedColumnNames(datasourceCode);
        String scope = rowScopeProvider.resolveFactoryScope(username, datasourceCode);
        ReadOnlyQueryExecutor.Limits limits = limits(datasource, request.maxRows());
        String system = promptBuilder.systemPrompt();
        String user = promptBuilder.firstUserPrompt(link, previous);
        int maxAttempts = Math.max(1, properties.getQuery().getMaxRepairAttempts() + 1);
        String lastSql = null;
        GuardResult lastGuard = null;
        QueryException lastError = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            String raw;
            try {
                raw = llmClient.complete(system, user);
            } catch (QueryException exception) {
                recordFailure(username, sessionId, datasourceCode, question, lastSql, lastGuard, link,
                        scope, start, exception);
                throw exception;
            }

            GeneratedSql generated;
            try {
                generated = responseParser.parse(raw);
            } catch (QueryException exception) {
                lastError = exception;
                if (attempt >= maxAttempts) {
                    recordFailure(username, sessionId, datasourceCode, question, lastSql, lastGuard, link,
                            scope, start, exception);
                    throw exception;
                }
                user = promptBuilder.repairUserPrompt(link, previous,
                        lastSql == null ? "(无)" : lastSql,
                        exception.getCode(), exception.getMessage());
                continue;
            }

            if (generated.needClarification()) {
                long duration = System.currentTimeMillis() - start;
                long turnId = audit.record(username, sessionId, datasourceCode, question, null,
                        linkTableNames(link), scope, 0, false, duration,
                        "CLARIFICATION", "CLARIFICATION_REQUIRED", "plan");
                sink.event("clarify", Map.of(
                        "question", generated.clarificationQuestion()));
                sink.event("audit", Map.of(
                        "turnId", turnId,
                        "durationMs", duration,
                        "status", "CLARIFICATION"));
                sink.event("done", Map.of("turnId", turnId, "status", "CLARIFICATION"));
                log.info("取数需要澄清 user={} datasource={} questionChars={} attempts={}",
                        username, datasourceCode, question.length(), attempt);
                return response(sessionId, turnId, "CLARIFICATION", question, generated, link, null,
                        generated.clarificationQuestion(), attempt, duration);
            }

            lastSql = generated.sql();
            sink.event("sql", sqlPayload(lastSql, generated, attempt));
            try {
                GuardResult guard = sqlGuard.check(lastSql, datasource.schemaSet(), allowedTables,
                        allowedColumns, catalogService.allColumnNames(datasourceCode));
                lastGuard = guard;
                sink.event("guard", Map.of(
                        "decision", "ALLOW",
                        "tables", guard.tables(),
                        "functions", guard.functions()));
                QueryResult result = executor.execute(datasourceCode, guard.sql(), scope, limits);
                long duration = System.currentTimeMillis() - start;
                long turnId = audit.record(username, sessionId, datasourceCode, question, guard.sql(),
                        guard.tables(), scope, result.rows().size(), result.truncated(),
                        duration, "SUCCESS", null, null);
                sink.event("rows", rowsPayload(result));
                if (generated.chart() != null && !generated.chart().isEmpty()) {
                    sink.event("chart", generated.chart());
                }
                sink.event("summary", Map.of(
                        "content", generated.explanation() == null ? "" : generated.explanation(),
                        "assumptions", generated.assumptions()));
                sink.event("audit", Map.of(
                        "turnId", turnId,
                        "durationMs", duration,
                        "rowCount", result.rows().size(),
                        "truncated", result.truncated()));
                sink.event("done", Map.of("turnId", turnId, "status", "SUCCESS"));
                log.info("取数成功 user={} datasource={} attempts={} rows={} truncated={}",
                        username, datasourceCode, attempt, result.rows().size(), result.truncated());
                return response(sessionId, turnId, "SUCCESS", question, generated, link, result,
                        null, attempt, duration);
            } catch (QueryException exception) {
                lastError = exception;
                if (attempt >= maxAttempts || !retryable(exception.getCode())) {
                    recordFailure(username, sessionId, datasourceCode, question, lastSql, lastGuard, link,
                            scope, start, exception);
                    throw exception;
                }
                log.info("取数失败，准备自纠错 user={} attempt={} code={} message={}",
                        username, attempt, exception.getCode(), exception.getMessage());
                user = promptBuilder.repairUserPrompt(link, previous, lastSql,
                        exception.getCode(), exception.getMessage());
            }
        }
        throw lastError == null
                ? new QueryException("SQL_GEN_FAILED", "generate", "未能生成可执行 SQL", true)
                : lastError;
    }

    private String validateQuestion(NlQueryRequest request) {
        if (request == null || request.datasourceCode() == null
                || request.datasourceCode().isBlank()) {
            throw new QueryException("INVALID_REQUEST", "input", "数据源不能为空");
        }
        String question = request.question() == null ? "" : request.question().trim();
        if (question.isEmpty()) {
            throw new QueryException("INVALID_QUESTION", "input", "问题不能为空");
        }
        if (question.length() > MAX_QUESTION) {
            throw new QueryException("INVALID_QUESTION", "input",
                    "问题不能超过 " + MAX_QUESTION + " 个字符");
        }
        return question;
    }

    private QueryProperties.Datasource resolveDatasource(String code) {
        try {
            return properties.requireDatasource(code);
        } catch (IllegalArgumentException exception) {
            throw new QueryException("DATASOURCE_NOT_FOUND", "input", exception.getMessage());
        }
    }

    private void recordFailure(String username, long sessionId, String datasourceCode, String question,
                               String sql, GuardResult guard, LinkResult link, String scope,
                               long start, QueryException exception) {
        audit.record(username, sessionId, datasourceCode, question, sql,
                guard == null ? linkTableNames(link) : guard.tables(), scope,
                0, false, System.currentTimeMillis() - start,
                "FAILED", exception.getCode(), exception.getStage());
    }

    private List<String> linkTableNames(LinkResult link) {
        return link.tables().stream().map(TableMeta::qualifiedName).toList();
    }

    private ReadOnlyQueryExecutor.Limits limits(QueryProperties.Datasource datasource,
                                                Integer maxRows) {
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

    private boolean retryable(String code) {
        return switch (code) {
            case "SQL_PARSE_FAILED", "SQL_EXECUTION_FAILED", "SQL_DUPLICATE_COLUMN",
                 "MODEL_INVALID_OUTPUT" -> true;
            default -> false;
        };
    }

    /**
     * 多轮跟进时把上一轮涉及的表补回上下文，避免“按产线拆开”只链接到产线维度。
     */
    private LinkResult augment(LinkResult link, PreviousTurn previous, String datasourceCode) {
        if (previous == null || previous.tables().isEmpty()) {
            return link;
        }
        CatalogView catalog = catalogService.load(datasourceCode);
        Map<String, TableMeta> byName = new LinkedHashMap<>();
        catalog.tables().forEach(table -> byName.put(table.qualifiedName(), table));

        LinkedHashSet<TableMeta> tables = new LinkedHashSet<>(link.tables());
        for (String name : previous.tables()) {
            TableMeta table = byName.get(name);
            if (table != null) {
                tables.add(table);
            }
        }
        List<TableMeta> mergedTables = tables.stream().limit(8).toList();
        Set<String> names = new LinkedHashSet<>();
        mergedTables.forEach(table -> names.add(table.qualifiedName()));

        LinkedHashSet<JoinHintMeta> hints = new LinkedHashSet<>(link.joinHints());
        for (JoinHintMeta hint : catalog.joinHints()) {
            if (names.contains(hint.leftTable()) && names.contains(hint.rightTable())) {
                hints.add(hint);
            }
        }
        return new LinkResult(link.question(), mergedTables, link.metrics(), link.dimensions(),
                List.copyOf(hints), link.confidence(), link.ambiguityReasons(),
                link.reason() + "；沿用上一轮表上下文");
    }

    private Map<String, Object> planPayload(LinkResult link) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tables", link.tables().stream().map(TableMeta::qualifiedName).toList());
        payload.put("metrics", link.metrics().stream()
                .map(metric -> Map.of("code", metric.code(), "name", metric.name())).toList());
        payload.put("dimensions", link.dimensions().stream()
                .map(dimension -> Map.of("code", dimension.code(), "name", dimension.name())).toList());
        payload.put("confidence", link.confidence());
        payload.put("ambiguityReasons", link.ambiguityReasons());
        payload.put("reason", link.reason());
        return payload;
    }

    private Map<String, Object> sqlPayload(String sql, GeneratedSql generated, int attempt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sql", sql);
        payload.put("attempt", attempt);
        payload.put("explanation", generated.explanation() == null ? "" : generated.explanation());
        return payload;
    }

    private Map<String, Object> rowsPayload(QueryResult result) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("columns", result.columns());
        payload.put("rows", result.rows());
        payload.put("rowCount", result.rows().size());
        payload.put("truncated", result.truncated());
        return payload;
    }

    private NlQueryResponse response(long sessionId, long turnId, String status, String question,
                                     GeneratedSql generated, LinkResult link, QueryResult result,
                                     String clarificationQuestion, int attempts, long duration) {
        return new NlQueryResponse(
                sessionId,
                turnId,
                status,
                question,
                generated.sql(),
                generated.explanation(),
                generated.assumptions(),
                generated.chart(),
                link.tables(),
                link.metrics(),
                link.dimensions(),
                link.joinHints(),
                link.confidence(),
                link.ambiguityReasons(),
                result == null ? List.of() : result.columns(),
                result == null ? List.of() : result.rows(),
                result == null ? 0 : result.rows().size(),
                result != null && result.truncated(),
                clarificationQuestion,
                attempts,
                duration);
    }
}
