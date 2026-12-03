package com.platform.ai.api.model;

/**
 * 专家配置；toolAccessMode 为 ALL 时使用全部启用工具，否则只使用显式绑定的工具。
 */
public record Expert(long id, String code, String name, String description, String systemPrompt,
                     String providerCode, String modelName, String toolAccessMode, int status) {
}
