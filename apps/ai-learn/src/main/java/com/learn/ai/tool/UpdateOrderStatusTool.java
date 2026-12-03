package com.learn.ai.tool;

import com.platform.ai.api.model.AiToolLevel;
import com.platform.ai.api.tool.AiTool;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

/**
 * 演示写入工具：修改订单状态。
 *
 * <p>仅配置管理员可见；模型触发时框架只登记待确认，管理员确认后才执行。</p>
 */
@Component
public class UpdateOrderStatusTool implements AiTool {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String code() {
        return "update_order_status";
    }

    @Override
    public String name() {
        return "修改订单状态";
    }

    @Override
    public String description() {
        return "修改演示订单状态，需要人工确认。";
    }

    @Override
    public String inputSchema() {
        return """
                {"type":"object","properties":{"orderNo":{"type":"string","description":"订单号"},"status":{"type":"string","description":"目标状态"}},"required":["orderNo","status"],"additionalProperties":false}
                """;
    }

    @Override
    public AiToolLevel level() {
        return AiToolLevel.WRITE;
    }

    @Override
    public String execute(Map<String, Object> arguments) {
        String orderNo = String.valueOf(arguments.getOrDefault("orderNo", ""));
        String status = String.valueOf(arguments.getOrDefault("status", ""));
        return objectMapper.writeValueAsString(Map.of(
                "success", true,
                "message", "订单 " + orderNo + " 状态已更新为 " + status));
    }
}
