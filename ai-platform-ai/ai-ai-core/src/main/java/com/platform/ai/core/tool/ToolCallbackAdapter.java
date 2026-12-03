package com.platform.ai.core.tool;

import com.platform.ai.api.model.AiToolLevel;
import com.platform.ai.api.model.ToolDef;
import com.platform.ai.core.service.ToolConfirmationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * 把平台的工具定义适配成 Spring AI 的 {@link ToolCallback}。
 *
 * <p>模型只接受字母、数字、下划线和连字符的工具名，因此这里做名称归一化和重名处理；
 * 执行失败返回结构化 JSON，不抛异常打断整段生成。</p>
 */
public final class ToolCallbackAdapter implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(ToolCallbackAdapter.class);
    private static final Pattern INVALID_NAME = Pattern.compile("[^A-Za-z0-9_-]");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final ToolDef tool;
    private final String exposedName;
    private final ToolRegistry registry;
    private final ToolConfirmationService confirmationService;
    private final String username;
    private final Consumer<Map<String, Object>> eventPublisher;
    private final AtomicLong callSequence;

    private ToolCallbackAdapter(ToolDef tool, String exposedName, ToolRegistry registry,
                                ToolConfirmationService confirmationService,
                                String username,
                                Consumer<Map<String, Object>> eventPublisher,
                                AtomicLong callSequence) {
        this.tool = tool;
        this.exposedName = exposedName;
        this.registry = registry;
        this.confirmationService = confirmationService;
        this.username = username;
        this.eventPublisher = eventPublisher;
        this.callSequence = callSequence;
    }

    /**
     * 批量创建回调并处理重名：工具编码允许点号，但模型只接受字母、数字、下划线和连字符。
     */
    public static List<ToolCallback> createAll(List<ToolDef> tools, ToolRegistry registry,
                                               ToolConfirmationService confirmationService,
                                               String username,
                                               Consumer<Map<String, Object>> eventPublisher) {
        return createAll(tools, registry, confirmationService, username, eventPublisher,
                new AtomicLong());
    }

    /**
     * 同一轮对话内共享调用序号，避免多个工具各自从 1 开始导致前端事件 ID 冲突。
     */
    public static List<ToolCallback> createAll(List<ToolDef> tools, ToolRegistry registry,
                                               ToolConfirmationService confirmationService,
                                               String username,
                                               Consumer<Map<String, Object>> eventPublisher,
                                               AtomicLong callSequence) {
        List<ToolCallback> callbacks = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();
        for (ToolDef tool : tools) {
            String base = INVALID_NAME.matcher(tool.code()).replaceAll("_");
            String name = base;
            int suffix = 2;
            while (!usedNames.add(name)) {
                name = base + "_" + suffix++;
            }
            callbacks.add(new ToolCallbackAdapter(tool, name, registry, confirmationService,
                    username, eventPublisher, callSequence));
        }
        return callbacks;
    }

    /**
     * 把平台工具定义翻译成模型可读的工具定义；Schema 缺失时退化为无参数对象。
     */
    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
                .name(exposedName)
                .description(tool.name() + "：" + (tool.description() == null ? "" : tool.description()))
                .inputSchema(tool.schemaJson() == null || tool.schemaJson().isBlank() ? "{\"type\":\"object\"}" : tool.schemaJson())
                .build();
    }

    /**
     * 执行工具并推送 running/success/failed 事件；返回值必须是字符串，模型据此继续推理。
     */
    @Override
    public String call(String toolInput) {
        long callId = callSequence.incrementAndGet();
        publish(callId, "running", null, null);
        Map<String, Object> arguments = parse(toolInput);
        // 外部工具的参数可能包含个人信息，不写入日志。
        if (registry.externalCodes().contains(tool.code())) {
            log.info("工具开始 code={} level={} 外部工具参数已隐去", tool.code(), tool.level());
        } else {
            log.info("工具开始 code={} level={} 参数={}", tool.code(), tool.level(), arguments);
        }
        if (tool.level() != AiToolLevel.READ) {
            String confirmationId = confirmationService.request(tool.code(), tool.name(),
                    tool.level(), arguments, username);
            publish(callId, "pending_confirmation", "需要人工确认", confirmationId);
            return JSON.writeValueAsString(Map.of(
                    "success", false,
                    "errorCode", "CONFIRMATION_REQUIRED",
                    "confirmationId", confirmationId,
                    "message", "该工具需要人工确认后执行"));
        }
        String result = registry.invoke(tool.code(), arguments);
        boolean success = !result.contains("\"success\":false");
        log.info("工具结束 code={} 成功={} 返回长度={}", tool.code(), success,
                result == null ? 0 : result.length());
        publish(callId, success ? "success" : "failed", result, null);
        return result;
    }

    private Map<String, Object> parse(String input) {
        if (input == null || input.isBlank()) {
            return Map.of();
        }
        try {
            return JSON.readValue(input, Map.class);
        } catch (RuntimeException exception) {
            return Map.of();
        }
    }

    private void publish(long callId, String status, String message, String confirmationId) {
        if (eventPublisher == null) {
            return;
        }
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("callId", callId);
        event.put("toolCode", tool.code());
        event.put("toolName", tool.name());
        event.put("level", tool.level().name());
        event.put("status", status);
        if (confirmationId != null) {
            event.put("confirmationId", confirmationId);
        }
        if (message != null && !message.isBlank()) {
            event.put("message", message.length() > 300 ? message.substring(0, 300) : message);
        }
        eventPublisher.accept(event);
    }
}
