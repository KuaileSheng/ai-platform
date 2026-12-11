package com.query.ai.eval;

import com.query.ai.config.QueryProperties;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 从 JSONL 资源加载评测用例。
 */
@Component
public class EvalCaseLoader {

    private final ResourceLoader resourceLoader;

    private final ObjectMapper objectMapper;

    private final QueryProperties properties;

    public EvalCaseLoader(ResourceLoader resourceLoader, ObjectMapper objectMapper,
                          QueryProperties properties) {
        this.resourceLoader = resourceLoader;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public List<EvalCase> load() {
        Resource resource = resourceLoader.getResource(properties.getEval().getCasesPath());
        List<EvalCase> cases = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                JsonNode root = objectMapper.readTree(line);
                cases.add(toCase(root));
            }
        } catch (Exception exception) {
            throw new IllegalStateException("读取评测用例失败：" + properties.getEval().getCasesPath(),
                    exception);
        }
        return List.copyOf(cases);
    }

    private EvalCase toCase(JsonNode root) {
        String id = root.path("id").asText();
        String question = root.path("question").asText();
        if (id.isBlank() || question.isBlank()) {
            throw new IllegalStateException("评测用例缺少 id 或 question：" + root);
        }
        JsonNode expectedNode = root.path("expected");
        if (!expectedNode.isObject()) {
            throw new IllegalStateException("评测用例缺少 expected：" + id);
        }
        String expectedType = expectedNode.path("type").asText("result");
        if (!"result".equals(expectedType) && !"clarification".equals(expectedType)
                && !"rejection".equals(expectedType)) {
            throw new IllegalStateException("评测用例 expected.type 非法：" + id);
        }
        List<String> columns = new ArrayList<>();
        if (expectedNode.path("columns").isArray()) {
            expectedNode.path("columns").forEach(node -> columns.add(node.asText()));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        if (expectedNode.path("rows").isArray()) {
            for (JsonNode row : expectedNode.path("rows")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> converted = objectMapper.convertValue(row, Map.class);
                rows.add(converted);
            }
        }
        List<String> tags = new ArrayList<>();
        if (root.path("tags").isArray()) {
            root.path("tags").forEach(node -> tags.add(node.asText()));
        }
        EvalCase.EvalExpected expected = new EvalCase.EvalExpected(
                expectedType,
                List.copyOf(columns),
                List.copyOf(rows),
                expectedNode.path("orderMatters").asBoolean(false),
                expectedNode.path("numericTolerance").asDouble(0.01),
                textOrNull(expectedNode, "errorCode"));
        return new EvalCase(
                id,
                question,
                root.path("datasource").asText("demo"),
                root.path("user").asText("admin"),
                List.copyOf(tags),
                expected,
                root.path("status").asText("draft"));
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
