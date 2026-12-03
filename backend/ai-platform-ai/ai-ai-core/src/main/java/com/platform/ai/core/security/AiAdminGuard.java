package com.platform.ai.core.security;

import com.platform.ai.api.AiCurrentUserProvider;
import com.platform.ai.api.exception.AiAccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * 配置管理员操作守卫。
 *
 * <p>框架不绑定具体权限系统，只通过 {@link AiCurrentUserProvider#isAdministrator()}
 * 判断；业务仓按自己的角色体系实现。</p>
 */
@Component
public class AiAdminGuard {

    private final AiCurrentUserProvider currentUserProvider;

    public AiAdminGuard(AiCurrentUserProvider currentUserProvider) {
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * 非配置管理员直接拒绝。
     */
    public void requireAdministrator() {
        if (!currentUserProvider.isAdministrator()) {
            throw new AiAccessDeniedException("仅配置管理员可执行该操作");
        }
    }
}
