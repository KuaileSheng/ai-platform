package com.platform.ai.web.controller;

import com.platform.ai.api.AiCurrentUserProvider;
import com.platform.ai.core.security.AiAdminGuard;
import com.platform.ai.core.service.ToolConfirmationService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 写入/危险工具的确认接口。
 *
 * <p>模型只登记待确认记录；管理员确认后执行，取消则不执行。</p>
 */
@RestController
@RequestMapping("/api/chat/tools")
public class ToolConfirmationController {

    private final ToolConfirmationService confirmationService;
    private final AiCurrentUserProvider currentUserProvider;
    private final AiAdminGuard adminGuard;

    public ToolConfirmationController(ToolConfirmationService confirmationService,
                                      AiCurrentUserProvider currentUserProvider,
                                      AiAdminGuard adminGuard) {
        this.confirmationService = confirmationService;
        this.currentUserProvider = currentUserProvider;
        this.adminGuard = adminGuard;
    }

    /**
     * 确认或取消工具执行。
     */
    @PostMapping("/{confirmationId}/confirm")
    public Map<String, Object> confirm(@PathVariable String confirmationId,
                                       @RequestBody ConfirmRequest request) {
        adminGuard.requireAdministrator();
        String username = currentUserProvider.currentUsername();
        if (!request.approved()) {
            confirmationService.cancel(confirmationId, username);
            return Map.of("ok", true, "executed", false);
        }
        String result = confirmationService.confirm(confirmationId, username);
        return Map.of("ok", true, "executed", true, "result", result);
    }

    public record ConfirmRequest(boolean approved) {
    }
}
