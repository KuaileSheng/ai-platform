package com.query.ai.nlsql;

import com.query.ai.error.QueryException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 解析模型返回的结构化 JSON。
 *
 * <p>模型可能返回 Markdown 代码块、前后解释或多余文本；这里只提取第一个 JSON 对象。
 * 解析失败是“可修复”的生成错误，交给上层做有限次自纠错。</p>
 */
@Component
public class SqlResponseParser {

    private final ObjectMapper objectMapper;

    public SqlResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public GeneratedSql parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw invalidOutput("模型返回为空");
        }
        String json = extractJson(raw);
        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (RuntimeException exception) {
            throw invalidOutput("模型输出不是合法 JSON");
        }
        if (root == null || !root.isObject()) {
            throw invalidOutput("模型输出不是 JSON 对象");
        }

        boolean needClarification = root.path("needClarification").asBoolean(false);
        String clarificationQuestion = text(root, "clarificationQuestion");
        String sql = text(root, "sql");
        if (!needClarification && sql.isBlank()) {
            throw invalidOutput("模型没有返回 SQL");
        }
        if (sql.endsWith(";")) {
            sql = sql.substring(0, sql.length() - 1).trim();
        }
        if (needClarification && clarificationQuestion.isBlank()) {
            clarificationQuestion = "请补充查询的时间范围、工厂范围或指标口径。";
        }

        List<String> assumptions = new ArrayList<>();
        JsonNode assumptionNode = root.get("assumptions");
        if (assumptionNode != null && assumptionNode.isArray()) {
            for (JsonNode item : assumptionNode) {
                if (item.isTextual() && !item.asText().isBlank()) {
                    assumptions.add(item.asText());
                }
            }
        }

        Map<String, Object> chart = null;
        JsonNode chartNode = root.get("chart");
        if (chartNode != null && chartNode.isObject()) {
            @SuppressWarnings("unchecked")
            Map<String, Object> converted = objectMapper.convertValue(chartNode, Map.class);
            chart = converted;
        }

        return new GeneratedSql(needClarification, clarificationQuestion, sql.trim(),
                text(root, "explanation"), List.copyOf(assumptions), chart);
    }

    private String extractJson(String raw) {
        String text = raw.trim();
        int first = text.indexOf('{');
        int last = text.lastIndexOf('}');
        if (first < 0 || last <= first) {
            throw invalidOutput("模型输出中没有 JSON 对象");
        }
        return text.substring(first, last + 1);
    }

    private String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node == null || node.isNull() ? "" : node.asText("").trim();
    }

    private QueryException invalidOutput(String message) {
        return new QueryException("MODEL_INVALID_OUTPUT", "generate", message, true);
    }
}
