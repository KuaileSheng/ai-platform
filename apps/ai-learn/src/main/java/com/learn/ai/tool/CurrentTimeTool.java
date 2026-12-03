package com.learn.ai.tool;

import com.platform.ai.api.tool.AiTool;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 当前时间工具：演示“无参数工具”的最简形态。
 */
@Component
public class CurrentTimeTool implements AiTool {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String code() {
        return "current_time";
    }

    @Override
    public String name() {
        return "当前时间";
    }

    @Override
    public String description() {
        return "获取服务器当前日期时间，用户问今天、现在几点时使用。";
    }

    @Override
    public String inputSchema() {
        return """
                {"type":"object","properties":{},"additionalProperties":false}
                """;
    }

    @Override
    public String execute(Map<String, Object> arguments) {
        return objectMapper.writeValueAsString(Map.of(
                "success", true,
                "now", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))));
    }
}
