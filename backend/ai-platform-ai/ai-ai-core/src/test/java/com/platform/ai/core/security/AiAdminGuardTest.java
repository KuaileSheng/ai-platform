package com.platform.ai.core.security;

import com.platform.ai.api.AiCurrentUserProvider;
import com.platform.ai.api.exception.AiAccessDeniedException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 配置管理员守卫。
 */
class AiAdminGuardTest {

    @Test
    void administratorIsAllowed() {
        AiAdminGuard guard = new AiAdminGuard(provider(true));
        assertDoesNotThrow(guard::requireAdministrator);
    }

    @Test
    void normalUserIsDenied() {
        AiAdminGuard guard = new AiAdminGuard(provider(false));
        assertThrows(AiAccessDeniedException.class, guard::requireAdministrator);
    }

    private static AiCurrentUserProvider provider(boolean admin) {
        return new AiCurrentUserProvider() {
            @Override
            public String currentUsername() {
                return admin ? "admin" : "demo";
            }

            @Override
            public boolean isAdministrator() {
                return admin;
            }
        };
    }
}
