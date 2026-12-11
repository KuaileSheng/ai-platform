package com.query.ai.web;

import com.platform.ai.api.AiCurrentUserProvider;
import com.query.ai.error.QueryException;
import com.query.ai.eval.EvalRunResponse;
import com.query.ai.eval.EvalRunner;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 评测入口，仅管理员可用。
 */
@RestController
@RequestMapping("/api/query/eval")
public class EvalController {

    private final EvalRunner evalRunner;

    private final AiCurrentUserProvider currentUserProvider;

    public EvalController(EvalRunner evalRunner, AiCurrentUserProvider currentUserProvider) {
        this.evalRunner = evalRunner;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/run")
    public EvalRunResponse run() {
        requireAdmin();
        return evalRunner.run();
    }

    @GetMapping("/runs/{runId}")
    public Map<String, Object> getRun(@PathVariable long runId) {
        requireAdmin();
        return evalRunner.getRun(runId);
    }

    private void requireAdmin() {
        if (!currentUserProvider.isAdministrator()) {
            throw new QueryException("FORBIDDEN", "auth", "仅管理员可运行评测");
        }
    }
}
