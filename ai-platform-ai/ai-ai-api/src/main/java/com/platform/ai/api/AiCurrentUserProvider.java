package com.platform.ai.api;

/**
 * 当前用户上下文适配。
 *
 * <p>框架不绑定具体认证实现，由业务仓提供 Bean；例如 Sa-Token、Spring Security
 * 或像 ai-learn 一样的演示登录。</p>
 */
public interface AiCurrentUserProvider {

    /**
     * 当前登录用户名；无法识别时返回业务约定的匿名标识。
     *
     * @return 用户名
     */
    String currentUsername();

    /**
     * 当前用户是否配置管理员；业务仓按自己的角色体系实现。
     *
     * @return true 表示可维护知识库、模型配置和使用写入/危险工具
     */
    default boolean isAdministrator() {
        return false;
    }
}
