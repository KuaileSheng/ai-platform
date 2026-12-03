package com.platform.ai.api.model;

/**
 * 回答范围。
 *
 * <p>普通用户使用 {@link #ENTERPRISE}：只回答企业系统相关问题，且必须以授权资料
 * 或工具结果为依据；配置管理员使用 {@link #OPEN}：可以开放式回答通用问题，
 * 涉及企业系统时仍优先依据资料和工具。</p>
 */
public enum AiAnswerScope {

    /** 企业范围：限制问答主题，拒绝闲聊和通用问题。 */
    ENTERPRISE,

    /** 开放范围：可以使用模型自身知识回答任意问题。 */
    OPEN;

    /**
     * 按管理员身份映射回答范围。
     */
    public static AiAnswerScope forAdministrator(boolean administrator) {
        return administrator ? OPEN : ENTERPRISE;
    }

    public boolean isOpen() {
        return this == OPEN;
    }
}
