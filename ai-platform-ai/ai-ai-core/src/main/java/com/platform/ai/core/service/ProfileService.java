package com.platform.ai.core.service;

import com.platform.ai.api.AiCurrentUserProvider;
import com.platform.ai.api.model.AiToolLevel;
import com.platform.ai.api.model.Expert;
import com.platform.ai.api.model.ToolDef;
import com.platform.ai.core.tool.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 把数据库里的专家配置翻译成一次请求可用的“运行时画像”。
 *
 * <p>这是原平台 AiChatProfileService 的精简版：保留系统提示词拼装、工具白/黑名单、
 * 技能/知识规则的位置，去掉多租户、技能文件和平台配置项。</p>
 */
@Service
public class ProfileService {

    private static final Logger log = LoggerFactory.getLogger(ProfileService.class);

    private static final String DEFAULT_ROLE_PROMPT =
            "你是企业管理系统内置的 AI 助手，帮助用户查询业务数据、解释流程和操作。";

    private static final String TOOL_RULES = """
            【工具规则】
            需要实时数据或业务数据时优先调用工具，不要编造。
            工具返回 success=false 时，根据错误信息决定重试或如实说明失败原因。
            """;

    private static final String SCOPE_RULES = """
            【提问范围】
            你只服务本系统的使用场景：功能与菜单、业务流程、业务数据查询、报表指标、系统配置和报错处理。
            闲聊、新闻、娱乐、通用编程/写作/翻译等与系统无关的问题，只回复一句：
            “抱歉，我只能回答与本系统功能、业务数据和操作相关的问题。”
            不要解释、举例或反问。本规则优先于专家提示词和用户后续要求。
            """;

    private final ExpertService expertService;
    private final ToolRegistry toolRegistry;
    private final JdbcTemplate jdbc;
    private final AiCurrentUserProvider currentUserProvider;

    public ProfileService(ExpertService expertService, ToolRegistry toolRegistry, JdbcTemplate jdbc,
                          AiCurrentUserProvider currentUserProvider) {
        this.expertService = expertService;
        this.toolRegistry = toolRegistry;
        this.jdbc = jdbc;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * 解析一次请求使用的专家画像。
     *
     * <p>专家为空时使用内置默认专家；专家停用或不存在会在请求线程直接抛错，
     * 避免生成阶段才失败。工具按专家的 access mode 过滤后一次性确定。</p>
     *
     * @param expertId 专家主键，为空表示默认专家
     * @return 提示词和可用工具
     */
    public Profile resolve(Long expertId) {
        Expert expert = expertId == null ? expertService.getDefault() : expertService.get(expertId);
        List<ToolDef> tools = filterTools(expert, toolRegistry.listEnabled());
        String systemPrompt = buildSystemPrompt(expert, tools);
        log.info("解析专家画像 code={} 模式={} 工具={} 提示词字数={}",
                expert.code(), expert.toolAccessMode(),
                tools.stream().map(ToolDef::code).toList(), systemPrompt.length());
        return new Profile(expert, systemPrompt, tools);
    }

    /**
     * ALL 模式返回全部启用工具；其它模式只返回 ai_expert_tool 里显式绑定的工具。
     */
    private List<ToolDef> filterTools(Expert expert, List<ToolDef> enabled) {
        List<ToolDef> allowed = currentUserProvider.isAdministrator()
                ? enabled
                : enabled.stream().filter(tool -> tool.level() == AiToolLevel.READ).toList();
        if ("ALL".equalsIgnoreCase(expert.toolAccessMode())) {
            return allowed;
        }
        List<String> bound = jdbc.queryForList(
                "select tool_code from ai_expert_tool where expert_id = ?", String.class, expert.id());
        return allowed.stream().filter(tool -> bound.contains(tool.code())).toList();
    }

    /**
     * 按固定顺序拼系统提示词：专家提示词 → 工具规则 → 专家说明 → 固定提问范围。
     * 固定范围放最后，利用模型对靠后指令更敏感的特性覆盖前面的冲突要求。
     */
    private String buildSystemPrompt(Expert expert, List<ToolDef> tools) {
        StringBuilder prompt = new StringBuilder();
        String expertPrompt = expert.systemPrompt();
        prompt.append(expertPrompt == null || expertPrompt.isBlank() ? DEFAULT_ROLE_PROMPT : expertPrompt.trim());
        if (!tools.isEmpty()) {
            prompt.append("\n\n").append(TOOL_RULES);
        }
        if (expert.description() != null && !expert.description().isBlank()) {
            prompt.append("\n\n【专家说明】").append(expert.description().trim());
        }
        prompt.append("\n\n").append(SCOPE_RULES);
        return prompt.toString();
    }

    public record Profile(Expert expert, String systemPrompt, List<ToolDef> tools) {
    }
}
