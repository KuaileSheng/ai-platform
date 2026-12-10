package com.query.ai.auth;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 最小登录实现：配置里的固定账号 + 内存 token。
 *
 * <p>token 只存内存，重启即失效；生产应替换为统一认证或 Redis 会话。</p>
 */
@Service
public class AuthService {

    public static final String ROLE_USER = "USER";

    public static final String ROLE_ADMIN = "ADMIN";

    private final AppProperties properties;

    private final Map<String, TokenSession> sessions = new ConcurrentHashMap<>();

    public AuthService(AppProperties properties) {
        this.properties = properties;
        if (properties.getTokenTtlHours() < 1) {
            throw new IllegalStateException("app.token-ttl-hours 必须大于 0");
        }
        if (properties.getAccounts().isEmpty()) {
            throw new IllegalStateException("app.accounts 至少需要一个演示账号");
        }
        for (AppProperties.Account account : properties.getAccounts()) {
            if (account.getUsername() == null || account.getUsername().isBlank()
                    || account.getPassword() == null || account.getPassword().isBlank()) {
                throw new IllegalStateException("演示账号的用户名和密码不能为空");
            }
            if (!ROLE_USER.equals(account.getRole()) && !ROLE_ADMIN.equals(account.getRole())) {
                throw new IllegalStateException("演示账号角色必须是 USER 或 ADMIN："
                        + account.getUsername());
            }
        }
    }

    /**
     * 校验账号并签发 token。
     */
    public Optional<LoginResult> login(String username, String password) {
        if (username == null || password == null) {
            return Optional.empty();
        }
        purgeExpired();
        Optional<AppProperties.Account> account = properties.getAccounts().stream()
                .filter(item -> username.equals(item.getUsername()) && password.equals(item.getPassword()))
                .findFirst();
        if (account.isEmpty()) {
            return Optional.empty();
        }
        String token = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(properties.getTokenTtlHours(), ChronoUnit.HOURS);
        sessions.put(token, new TokenSession(username, account.get().getRole(), expiresAt));
        return Optional.of(new LoginResult(token, username, account.get().getRole(), expiresAt));
    }

    /**
     * 校验 token 并返回用户与角色；过期 token 顺手清理。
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

    /**
     * 清理过期 token，避免长时间运行时内存无限增长。
     */
    private void purgeExpired() {
        Instant now = Instant.now();
        sessions.entrySet().removeIf(entry -> entry.getValue().expiresAt().isBefore(now));
    }

    private record TokenSession(String username, String role, Instant expiresAt) {
    }

    public record LoginUser(String username, String role) {
    }

    public record LoginResult(String token, String username, String role, Instant expiresAt) {
    }
}
