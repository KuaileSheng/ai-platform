package com.learn.ai.auth;

import com.learn.ai.config.AppProperties;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 最小登录实现：普通用户与配置管理员两个固定账号 + 内存 token。
 *
 * <p>生产项目会使用 Sa-Token / Spring Security / Redis 会话；这里保留“登录后拿 token、
 * 请求带 token、会话绑定用户和角色”的骨架。</p>
 */
@Service
public class AuthService {

    public static final String ROLE_USER = "USER";
    public static final String ROLE_ADMIN = "ADMIN";

    private final AppProperties properties;
    private final Map<String, TokenSession> sessions = new ConcurrentHashMap<>();

    public AuthService(AppProperties properties) {
        this.properties = properties;
    }

    /**
     * 校验账号并签发 token；普通用户与管理员使用不同固定账号。
     */
    public Optional<LoginResult> login(String username, String password) {
        AppProperties.DemoUser user = properties.getDemoUser();
        AppProperties.AdminUser admin = properties.getAdminUser();
        String role;
        if (user.getUsername().equals(username) && user.getPassword().equals(password)) {
            role = ROLE_USER;
        } else if (admin.getUsername().equals(username) && admin.getPassword().equals(password)) {
            role = ROLE_ADMIN;
        } else {
            return Optional.empty();
        }
        String token = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(properties.getTokenTtlHours(), ChronoUnit.HOURS);
        sessions.put(token, new TokenSession(username, role, expiresAt));
        return Optional.of(new LoginResult(token, username, role, expiresAt));
    }

    /**
     * 校验 token 并返回用户与角色；过期 token 会被顺手清理。
     */
    public Optional<LoginUser> authenticate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        TokenSession session = sessions.get(token);
        if (session == null || session.expiresAt().isBefore(Instant.now())) {
            sessions.remove(token);
            return Optional.empty();
        }
        return Optional.of(new LoginUser(session.username(), session.role()));
    }

    public void logout(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    private record TokenSession(String username, String role, Instant expiresAt) {
    }

    public record LoginUser(String username, String role) {
    }

    public record LoginResult(String token, String username, String role, Instant expiresAt) {
    }
}
