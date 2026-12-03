package com.learn.ai.controller;

import com.platform.ai.api.model.AiAnswerScope;
import com.platform.ai.core.service.ExpertService;
import com.platform.ai.core.service.ProfileService;
import com.platform.ai.core.service.ProviderService;
import com.platform.ai.core.tool.ToolRegistry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习中心接口。
 *
 * <p>把运行时配置、提示词拼装结果、工具执行和微调样本暴露给学习页面，
 * 让每个章节的案例都能观察真实数据；不改变对话和知识库的既有行为。</p>
 */
@RestController
@RequestMapping("/api/learning")
public class LearningController {

    private final ExpertService expertService;
    private final ProfileService profileService;
    private final ProviderService providerService;
    private final ToolRegistry toolRegistry;
    private final JdbcTemplate jdbc;

    public LearningController(ExpertService expertService, ProfileService profileService,
                              ProviderService providerService, ToolRegistry toolRegistry,
                              JdbcTemplate jdbc) {
        this.expertService = expertService;
        this.profileService = profileService;
        this.providerService = providerService;
        this.toolRegistry = toolRegistry;
        this.jdbc = jdbc;
    }

    /**
     * 学习页面需要的运行时快照：专家、工具、知识库规模和模型配置。
     */
    @GetMapping("/overview")
    public Map<String, Object> overview() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("experts", expertService.list());
        result.put("tools", jdbc.query("""
                select tool_code, tool_name, description, schema_json, status, built_in
                from ai_tool order by tool_code
                """, (rs, rowNum) -> {
            Map<String, Object> tool = new LinkedHashMap<>();
            tool.put("code", rs.getString("tool_code"));
            tool.put("name", rs.getString("tool_name"));
            tool.put("description", rs.getString("description"));
            tool.put("schema", rs.getString("schema_json"));
            tool.put("enabled", rs.getInt("status") == 1);
            tool.put("builtIn", rs.getBoolean("built_in"));
            return tool;
        }));
        result.put("knowledge", Map.of(
                "documents", count("select count(*) from ai_knowledge_document where status = 1"),
                "chunks", count("select count(*) from ai_knowledge_chunk")));
        try {
            result.put("provider", providerService.view());
        } catch (RuntimeException exception) {
            Map<String, Object> provider = new LinkedHashMap<>();
            provider.put("configured", false);
            provider.put("message", exception.getMessage());
            result.put("provider", provider);
        }
        return result;
    }

    /**
     * 预览某个专家最终拼出的系统提示词和可用工具。
     *
     * <p>直接复用 {@link ProfileService#resolve(Long, AiAnswerScope)}，保证学习页面看到的就是对话时使用的输入。</p>
     */
    @PostMapping("/prompt-preview")
    public Map<String, Object> promptPreview(@RequestBody PromptPreviewRequest request) {
        AiAnswerScope scope = request.scope() == null || request.scope().isBlank()
                ? AiAnswerScope.ENTERPRISE
                : AiAnswerScope.valueOf(request.scope());
        ProfileService.Profile profile = profileService.resolve(request.expertId(), scope);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("expert", profile.expert());
        result.put("systemPrompt", profile.systemPrompt());
        result.put("tools", profile.tools());
        return result;
    }

    /**
     * 直接执行一次已注册工具，便于观察参数、返回值和失败形态。
     */
    @PostMapping("/tools/invoke")
    public Map<String, Object> invokeTool(@RequestBody ToolInvokeRequest request) {
        if (request.toolCode() == null || request.toolCode().isBlank()) {
            throw new IllegalArgumentException("请选择工具");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("toolCode", request.toolCode());
        result.put("output", toolRegistry.invoke(request.toolCode(), request.args()));
        return result;
    }

    /**
     * 从知识片段生成微调数据格式示例。
     *
     * <p>只演示 chat-jsonl 的形状，不做质量清洗；真实训练集需要人工标注、去重和评测集拆分。</p>
     */
    @GetMapping("/finetune-sample")
    public Map<String, Object> finetuneSample(@RequestParam(defaultValue = "12") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        List<Map<String, Object>> rows = jdbc.query("""
                select d.title, c.section_path, c.content
                from ai_knowledge_chunk c
                join ai_knowledge_document d on d.id = c.document_id
                where d.status = 1
                order by c.id
                limit ?
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("title", rs.getString("title"));
            row.put("section", rs.getString("section_path"));
            row.put("content", truncate(rs.getString("content"), 1200));
            return row;
        }, safeLimit);

        List<Map<String, Object>> examples = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String title = row.get("title") == null ? "知识资料" : row.get("title").toString();
            String section = row.get("section") == null || row.get("section").toString().isBlank()
                    ? title : row.get("section").toString();
            String content = row.get("content") == null ? "" : row.get("content").toString();
            Map<String, Object> example = new LinkedHashMap<>();
            example.put("messages", List.of(
                    Map.of("role", "system", "content", "你是企业知识助手，只能依据给定资料回答。"),
                    Map.of("role", "user", "content", "请说明《" + title + "》中“" + section + "”的内容。"),
                    Map.of("role", "assistant", "content", content)));
            examples.add(example);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("format", "chat-jsonl");
        result.put("note", "示例只用于演示微调数据格式，不构成可直接训练的语料；真实数据需要人工校对、去重并拆分评测集。");
        result.put("count", examples.size());
        result.put("examples", examples);
        return result;
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value == null ? "" : value;
        }
        return value.substring(0, max) + "…";
    }

    public record PromptPreviewRequest(Long expertId, String scope) {
    }

    public record ToolInvokeRequest(String toolCode, Map<String, Object> args) {
    }
}
