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
 * 最小登录实现：固定演示账号 + 内存 token。
 *
 * <p>生产项目会使用 Sa-Token / Spring Security / Redis 会话；这里保留“登录后拿 token、
 * 请求带 token、会话绑定用户”的骨架，避免把学习重点放到安全框架上。</p>
 */
@Service
public class AuthService {

    private final AppProperties properties;
    private final Map<String, TokenSession> sessions = new ConcurrentHashMap<>();

    public AuthService(AppProperties properties) {
        this.properties = properties;
    }

    /**
     * 校验固定演示账号并签发 token；token 只存在当前进程内存中。
     */
    public Optional<LoginResult> login(String username, String password) {
        AppProperties.DemoUser user = properties.getDemoUser();
        if (!user.getUsername().equals(username) || !user.getPassword().equals(password)) {
            return Optional.empty();
        }
        String token = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(properties.getTokenTtlHours(), ChronoUnit.HOURS);
        sessions.put(token, new TokenSession(user.getUsername(), expiresAt));
        return Optional.of(new LoginResult(token, user.getUsername(), expiresAt));
    }

    /**
     * 校验 token 是否有效；过期 token 会被顺手清理。
     */
    public Optional<String> username(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        TokenSession session = sessions.get(token);
        if (session == null || session.expiresAt().isBefore(Instant.now())) {
            sessions.remove(token);
            return Optional.empty();
        }
        return Optional.of(session.username());
    }

    /**
     * 删除 token；前端退出时调用，不依赖服务端结果。
     */
    public void logout(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    private record TokenSession(String username, Instant expiresAt) {
    }

    public record LoginResult(String token, String username, Instant expiresAt) {
    }
}
