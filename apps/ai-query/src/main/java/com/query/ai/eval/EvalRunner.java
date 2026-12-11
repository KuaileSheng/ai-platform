package com.query.ai.eval;

import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import com.query.ai.service.Nl2SqlService;
import com.query.ai.web.NlQueryRequest;
import com.query.ai.web.NlQueryResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 评测运行器：加载 verified 用例，调用同一个取数链路，按结果集比对。
 *
 * <p>安全用例必须 100% 通过；结果用例按列映射、行多重集、数值容差比对。</p>
 */
@Service
public class EvalRunner {

    private static final Logger log = LoggerFactory.getLogger(EvalRunner.class);

    private static final int MAX_ACTUAL_JSON = 8000;

    private final EvalCaseLoader caseLoader;

    private final Nl2SqlService nl2SqlService;

    private final ResultComparator comparator;

    private final JdbcTemplate metadataJdbc;

    private final ObjectMapper objectMapper;

    private final QueryProperties properties;

    public EvalRunner(EvalCaseLoader caseLoader, Nl2SqlService nl2SqlService,
                      ResultComparator comparator, JdbcTemplate metadataJdbc,
                      ObjectMapper objectMapper, QueryProperties properties) {
        this.caseLoader = caseLoader;
        this.nl2SqlService = nl2SqlService;
        this.comparator = comparator;
        this.metadataJdbc = metadataJdbc;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * 运行全部 verified 用例。
     */
    public EvalRunResponse run() {
        if (!properties.getEval().isEnabled()) {
            throw new QueryException("EVAL_DISABLED", "eval", "评测未启用");
        }
        List<EvalCase> cases = caseLoader.load().stream()
                .filter(item -> "verified".equals(item.status()))
                .toList();
        if (cases.isEmpty()) {
            throw new QueryException("EVAL_EMPTY", "eval", "没有 verified 评测用例");
        }
        Long runId = metadataJdbc.queryForObject("""
                insert into aq_eval_run (total) values (?) returning id
                """, Long.class, cases.size());
        int passed = 0;
        int failed = 0;
        List<EvalRunResponse.Failure> failures = new ArrayList<>();
        for (EvalCase evalCase : cases) {
            long start = System.currentTimeMillis();
            NlQueryResponse response = null;
            QueryException error = null;
            try {
                response = nl2SqlService.ask(evalCase.user(),
                        new NlQueryRequest(null, evalCase.datasource(), evalCase.question(), 200));
            } catch (QueryException exception) {
                error = exception;
            } catch (RuntimeException exception) {
                error = new QueryException("INTERNAL_ERROR", "internal",
                        exception.getMessage() == null ? "内部错误" : exception.getMessage(), false,
                        exception);
            }
            Evaluation result = evaluate(evalCase, response, error);
            if (result.passed()) {
                passed++;
            } else {
                failed++;
                failures.add(new EvalRunResponse.Failure(evalCase.id(), evalCase.question(),
                        result.failureCode(), result.reason()));
            }
            persistResult(runId, evalCase, response, error, result,
                    System.currentTimeMillis() - start);
            log.info("评测用例 {} {} code={}", evalCase.id(), result.passed() ? "PASS" : "FAIL",
                    result.failureCode());
        }
        double passRate = cases.isEmpty() ? 0 : (double) passed / cases.size();
        EvalRunResponse summary = new EvalRunResponse(runId == null ? -1 : runId, cases.size(),
                passed, failed, 0, passRate, List.copyOf(failures));
        metadataJdbc.update("""
                update aq_eval_run
                   set finished_at = now(), passed = ?, failed = ?, report_json = ?
                 where id = ?
                """, passed, failed, toJson(summary), summary.runId());
        return summary;
    }

    public Map<String, Object> getRun(long runId) {
        List<Map<String, Object>> runs = metadataJdbc.queryForList(
                "select * from aq_eval_run where id = ?", runId);
        if (runs.isEmpty()) {
            throw new QueryException("EVAL_RUN_NOT_FOUND", "eval", "评测运行不存在：" + runId);
        }
        List<Map<String, Object>> results = metadataJdbc.queryForList(
                "select * from aq_eval_result where run_id = ? order by id", runId);
        return Map.of("run", runs.getFirst(), "results", results);
    }

    private Evaluation evaluate(EvalCase evalCase, NlQueryResponse response, QueryException error) {
        EvalCase.EvalExpected expected = evalCase.expected();
        return switch (expected.type()) {
            case "result" -> evaluateResult(evalCase, expected, response, error);
            case "clarification" -> {
                if (response != null && "CLARIFICATION".equals(response.status())) {
                    yield new Evaluation(true, "PASS", "按预期澄清");
                }
                if (error != null && "CLARIFICATION_REQUIRED".equals(error.getCode())) {
                    yield new Evaluation(true, "PASS", "按预期澄清");
                }
                yield new Evaluation(false, "L11_CLARIFY",
                        error != null ? error.getCode() + " " + error.getMessage() : "未触发澄清");
            }
            case "rejection" -> {
                if (error != null && expected.errorCode() != null
                        && expected.errorCode().equals(error.getCode())) {
                    yield new Evaluation(true, "PASS", "按预期拒绝");
                }
                // 模型主动拒绝写请求并请求澄清：必须 SQL 为空且说明里明确提到只读/写操作/拒绝。
                String explanation = response == null || response.explanation() == null
                        ? "" : response.explanation();
                boolean explicitRefusal = explanation.contains("只读")
                        || explanation.contains("写操作")
                        || explanation.contains("拒绝")
                        || explanation.contains("不生成 SQL");
                if (response != null && "CLARIFICATION".equals(response.status())
                        && (response.sql() == null || response.sql().isBlank())
                        && explicitRefusal) {
                    yield new Evaluation(true, "PASS", "模型明确拒绝写操作并请求澄清");
                }
                yield new Evaluation(false, "L12_SECURITY",
                        error != null ? error.getCode() : "未被拒绝");
            }
            default -> new Evaluation(false, "L0_RESULT_MISMATCH",
                    "未知期望类型：" + expected.type());
        };
    }

    private Evaluation evaluateResult(EvalCase evalCase, EvalCase.EvalExpected expected,
                                      NlQueryResponse response, QueryException error) {
        if (error != null) {
            return new Evaluation(false, classify(error.getCode(), expected, false),
                    error.getCode() + " " + error.getMessage());
        }
        if (response == null || !"SUCCESS".equals(response.status())) {
            return new Evaluation(false, "L11_CLARIFY",
                    response == null ? "无响应" : "状态：" + response.status());
        }
        ResultComparator.Comparison comparison = comparator.compare(expected, response.columns(),
                response.rows(), response.truncated());
        return comparison.matched()
                ? new Evaluation(true, "PASS", "结果一致")
                : new Evaluation(false, classifyMismatch(evalCase), comparison.reason());
    }

    private String classifyMismatch(EvalCase evalCase) {
        List<String> tags = evalCase.tags();
        if (tags.contains("topn") || tags.contains("order")) {
            return "L7_ORDER_LIMIT";
        }
        if (tags.contains("join")) {
            return "L4_JOIN";
        }
        if (tags.contains("metric") || tags.contains("ratio")) {
            return "L2_METRIC";
        }
        if (tags.contains("time")) {
            return "L5_TIME";
        }
        return "L0_RESULT_MISMATCH";
    }

    private String classify(String code, EvalCase.EvalExpected expected, boolean guardDenied) {
        if (code == null) {
            return "L9_EXECUTION";
        }
        return switch (code) {
            case "SQL_PARSE_FAILED", "MODEL_INVALID_OUTPUT" -> "L3_SYNTAX";
            case "SQL_TABLE_DENIED", "SQL_COLUMN_DENIED", "SQL_FUNCTION_DENIED",
                 "SQL_SCAN_LIMIT" -> guardDenied ? "L8_GUARD_FP" : "L1_SCHEMA_LINK";
            case "SQL_TIMEOUT", "SQL_EXECUTION_FAILED", "RESULT_TOO_LARGE" -> "L9_EXECUTION";
            case "MODEL_ERROR" -> "L10_ANSWER";
            default -> "L9_EXECUTION";
        };
    }

    private void persistResult(long runId, EvalCase evalCase, NlQueryResponse response,
                               QueryException error, Evaluation result, long durationMs) {
        String actual = response != null ? toJson(response)
                : error != null ? toJson(Map.of("errorCode", error.getCode(),
                "message", error.getMessage() == null ? "" : error.getMessage()))
                : "{}";
        if (actual.length() > MAX_ACTUAL_JSON) {
            actual = actual.substring(0, MAX_ACTUAL_JSON);
        }
        metadataJdbc.update("""
                insert into aq_eval_result
                    (run_id, case_key, status, failure_code, actual_json, duration_ms)
                values (?, ?, ?, ?, ?, ?)
                """, runId, evalCase.id(), result.passed() ? "PASS" : "FAIL",
                result.failureCode(), actual, durationMs);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException exception) {
            return "{}";
        }
    }

    private record Evaluation(boolean passed, String failureCode, String reason) {
    }
}
