package com.query.ai.eval;

import java.util.List;
import java.util.Map;

/**
 * 一条评测用例。
 */
public record EvalCase(String id, String question, String datasource, String user,
                       List<String> tags, EvalExpected expected, String status) {

    /**
     * 期望结果。
     */
    public record EvalExpected(String type, List<String> columns,
                               List<Map<String, Object>> rows, boolean orderMatters,
                               double numericTolerance, String errorCode) {
    }
}
