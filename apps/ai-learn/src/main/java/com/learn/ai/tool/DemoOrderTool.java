package com.learn.ai.tool;

import com.platform.ai.api.tool.AiTool;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 演示用的订单查询工具。
 *
 * <p>真实项目把这里换成订单 Service / Mapper 即可；学习重点是“模型如何通过工具拿到业务数据”，
 * 不是订单模型本身。</p>
 */
@Component
public class DemoOrderTool implements AiTool {

    private static final List<Map<String, Object>> ORDERS = List.of(
            Map.of("orderNo", "SO-2026-001", "customer", "杭州一厂", "style", "JS-1001",
                    "quantity", 1200, "status", "生产中", "dueDate", "2026-11-20"),
            Map.of("orderNo", "SO-2026-002", "customer", "宁波二厂", "style", "JS-2008",
                    "quantity", 800, "status", "待排产", "dueDate", "2026-11-25"),
            Map.of("orderNo", "SO-2026-003", "customer", "苏州三厂", "style", "JS-3006",
                    "quantity", 2400, "status", "已完工", "dueDate", "2026-11-10"));

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String code() {
        return "demo_orders";
    }

    @Override
    public String name() {
        return "演示订单查询";
    }

    @Override
    public String description() {
        return "按订单号、客户或款号查询演示订单，参数 keyword 可选。";
    }

    @Override
    public String inputSchema() {
        return """
                {"type":"object","properties":{"keyword":{"type":"string","description":"订单号、客户或款号关键字"}},"additionalProperties":false}
                """;
    }

    @Override
    public String execute(Map<String, Object> arguments) {
        String keyword = String.valueOf(arguments.getOrDefault("keyword", "")).trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> result = keyword.isEmpty()
                ? ORDERS
                : ORDERS.stream().filter(order -> order.values().stream()
                        .anyMatch(value -> String.valueOf(value).toLowerCase(Locale.ROOT).contains(keyword)))
                .toList();
        return objectMapper.writeValueAsString(Map.of("success", true, "orders", result));
    }
}
