package com.query.ai.eval;

import java.util.List;

/**
 * 一次评测的汇总。
 */
public record EvalRunResponse(long runId, int total, int passed, int failed, int skipped,
                              double passRate, List<Failure> failures) {

    /**
     * 失败用例。
     */
    public record Failure(String id, String question, String failureCode, String reason) {
    }
}
