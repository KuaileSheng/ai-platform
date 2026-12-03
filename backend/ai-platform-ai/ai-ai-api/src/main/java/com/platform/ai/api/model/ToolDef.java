package com.platform.ai.api.model;

/**
 * 数据库中启用的工具定义，是代码工具与模型之间的最小投影。
 */
public record ToolDef(String code, String name, String description, String schemaJson,
                      AiToolLevel level) {
}
