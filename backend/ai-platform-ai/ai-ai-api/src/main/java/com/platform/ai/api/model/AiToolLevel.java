package com.platform.ai.api.model;

/**
 * 工具风险级别。
 *
 * <p>只读工具所有用户可用；写入和危险工具仅配置管理员可用，且必须人工确认。</p>
 */
public enum AiToolLevel {
    READ,
    WRITE,
    DANGER
}
