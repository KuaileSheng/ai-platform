package com.platform.ai.api.tool;

import com.platform.ai.api.model.AiToolLevel;

import java.util.Map;

/**
 * 业务工具的最小契约。
 *
 * <p>实现类加 {@code @Component} 后，启动时由 {@link ToolRegistry} 同步到 ai_tool 表；
 * 模型只看到工具编码、名称、描述和参数 Schema，真正执行仍由注册中心分发。</p>
 */
public interface AiTool {

    String code();

    String name();

    String description();

    /**
     * JSON Schema 字符串，例如 {@code {"type":"object","properties":{...}}}。
     */
    String inputSchema();

    /**
     * 风险级别；默认只读。
     *
     * @return 工具级别
     */
    default AiToolLevel level() {
        return AiToolLevel.READ;
    }

    /**
     * 是否访问企业外部资源。
     *
     * <p>联网搜索、外部网页抓取等工具即使只读，也不应在企业受限范围暴露，
     * 避免把内部问题带到外部服务。</p>
     *
     * @return true 表示外部工具
     */
    default boolean external() {
        return false;
    }

    /**
     * 执行工具并返回 JSON 字符串。
     */
    String execute(Map<String, Object> arguments) throws Exception;
}
