package com.platform.ai.core.tool;

import com.platform.ai.api.model.AiToolLevel;
import com.platform.ai.api.model.ToolDef;
import com.platform.ai.api.tool.AiTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 代码注册的工具中心。
 *
 * <p>启动时把 Spring 容器里的 {@link AiTool} 写入 ai_tool，运行时按编码查询启用状态并执行。
 * 原平台还会按 ownerService 路由到本地或 Dubbo；学习项目只有本地执行。</p>
 */
@Component
public class ToolRegistry implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    private final Map<String, AiTool> beans;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ToolRegistry(List<AiTool> tools, JdbcTemplate jdbc) {
        this.beans = new LinkedHashMap<>();
        tools.forEach(tool -> beans.put(tool.code(), tool));
        this.jdbc = jdbc;
    }

    /**
     * 在容器启动完成后同步工具，确保 schema.sql 已经建好 ai_tool 表。
     */
    @Override
    public void run(ApplicationArguments args) {
        sync();
    }

    /**
     * 把代码注册的工具写入 ai_tool。
     *
     * <p>新增时使用定义里的默认状态；已存在时只刷新名称、描述和参数 Schema，
     * 不覆盖管理员在页面上的启停设置。</p>
     */
    public void sync() {
        beans.values().forEach(tool -> {
            // 更新时不动 status，保留管理员在页面上的启停设置。
            jdbc.update("""
                            insert into ai_tool (tool_code, tool_name, description, schema_json, level, built_in)
                            values (?, ?, ?, ?, ?, true)
                            on conflict (tool_code)
                            do update set tool_name = excluded.tool_name,
                                          description = excluded.description,
                                          schema_json = excluded.schema_json,
                                          level = excluded.level
                            """,
                    tool.code(), tool.name(), tool.description(), tool.inputSchema(),
                    tool.level().name());
        });
        log.info("已同步 {} 个 AI 工具", beans.size());
    }

    /**
     * 查询所有启用工具，供专家画像过滤后暴露给模型。
     */
    public List<ToolDef> listEnabled() {
        return jdbc.query("""
                        select tool_code, tool_name, description, schema_json, level
                        from ai_tool where status = 1 order by tool_code
                        """,
                (rs, rowNum) -> new ToolDef(rs.getString("tool_code"), rs.getString("tool_name"),
                        rs.getString("description"), rs.getString("schema_json"),
                        AiToolLevel.valueOf(rs.getString("level"))))
                // 关闭某个工具后数据库可能还留着旧记录，只暴露代码里真实存在的工具。
                .stream().filter(tool -> beans.containsKey(tool.code())).toList();
    }

    /**
     * 代码定义的外部工具编码；企业受限范围不暴露这些工具。
     */
    public Set<String> externalCodes() {
        return beans.values().stream()
                .filter(AiTool::external)
                .map(AiTool::code)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 按工具编码执行本地 Bean。
     *
     * <p>失败统一转成 JSON 错误返回，不向模型抛异常；模型看到失败原因后可以换参数重试，
     * 抛异常则会直接中断整段生成。</p>
     */
    public String invoke(String code, Map<String, Object> arguments) {
        AiTool tool = beans.get(code);
        if (tool == null) {
            return error("TOOL_NOT_FOUND", "工具不存在：" + code);
        }
        try {
            return tool.execute(arguments == null ? Map.of() : arguments);
        } catch (Exception exception) {
            log.warn("工具执行失败，code={}", code, exception);
            return error("TOOL_EXECUTE_FAILED", exception.getMessage());
        }
    }

    private String error(String code, String message) {
        return objectMapper.writeValueAsString(Map.of(
                "success", false,
                "errorCode", code,
                "errorMessage", message == null ? "工具执行失败" : message));
    }
}
