package com.platform.ai.core.service;

import com.platform.ai.api.model.AiToolLevel;
import com.platform.ai.core.tool.ToolRegistry;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 写入/危险工具的人工确认。
 *
 * <p>模型触发写入/危险工具时只登记待确认记录，不直接执行；管理员确认后才调用工具。
 * 这是单实例学习版，生产化应改为持久化 + 过期清理 + 审计。</p>
 */
@Service
public class ToolConfirmationService {

    private static final long TTL_SECONDS = 600;

    private final ToolRegistry toolRegistry;
    private final Map<String, PendingTool> pending = new ConcurrentHashMap<>();

    public ToolConfirmationService(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
    }

    /**
     * 登记待确认工具，返回确认 ID。
     */
    public String request(String toolCode, String toolName, AiToolLevel level,
                          Map<String, Object> arguments, String username) {
        String id = UUID.randomUUID().toString();
        pending.put(id, new PendingTool(toolCode, toolName, level, arguments, username,
                Instant.now().plusSeconds(TTL_SECONDS)));
        return id;
    }

    /**
     * 确认并执行；确认人必须与发起人一致。
     */
    public String confirm(String id, String username) {
        PendingTool tool = require(id, username);
        pending.remove(id);
        return toolRegistry.invoke(tool.toolCode(), tool.arguments());
    }

    /**
     * 取消确认，不执行工具。
     */
    public void cancel(String id, String username) {
        require(id, username);
        pending.remove(id);
    }

    private PendingTool require(String id, String username) {
        PendingTool tool = pending.get(id);
        if (tool == null) {
            throw new IllegalArgumentException("确认已失效或不存在");
        }
        if (tool.expiresAt().isBefore(Instant.now())) {
            pending.remove(id);
            throw new IllegalArgumentException("确认已过期");
        }
        if (!tool.username().equals(username)) {
            throw new IllegalArgumentException("确认不属于当前用户");
        }
        return tool;
    }

    private record PendingTool(String toolCode, String toolName, AiToolLevel level,
                               Map<String, Object> arguments, String username,
                               Instant expiresAt) {
    }
}
