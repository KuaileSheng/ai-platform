package com.query.ai.auth;

import com.query.ai.error.QueryException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 演示登录接口。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 账号密码登录，返回 token。
     */
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest request) {
        if (request == null || request.username() == null || request.password() == null) {
            throw new QueryException("AUTH_FAILED", "auth", "账号或密码错误");
        }
        return authService.login(request.username(), request.password())
                .<Map<String, Object>>map(result -> {
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("token", result.token());
                    body.put("username", result.username());
                    body.put("role", String.valueOf(result.role()));
                    body.put("expiresAt", result.expiresAt().toString());
                    return body;
                })
                .orElseThrow(() -> new QueryException("AUTH_FAILED", "auth", "账号或密码错误"));
    }

    /**
     * 当前登录用户。
     */
    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) {
        return Map.of(
                "username", String.valueOf(request.getAttribute(AuthInterceptor.USERNAME_ATTRIBUTE)),
                "role", String.valueOf(request.getAttribute(AuthInterceptor.ROLE_ATTRIBUTE)));
    }

    /**
     * 退出登录。
     */
    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        Object token = request.getAttribute(AuthInterceptor.TOKEN_ATTRIBUTE);
        authService.logout(token == null ? null : token.toString());
        return Map.of("ok", true);
    }

    public record LoginRequest(String username, String password) {
    }
}
