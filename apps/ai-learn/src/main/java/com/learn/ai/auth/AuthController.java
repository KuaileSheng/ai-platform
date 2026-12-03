package com.learn.ai.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 登录、当前用户和退出接口。
 *
 * <p>学习版只校验固定演示账号，token 存在内存里；后端重启后所有 token 失效，
 * 需要重新登录。</p>
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 校验固定账号并签发 token；失败统一返回“用户名或密码错误”，不区分具体原因。
     */
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest request) {
        return authService.login(request.username(), request.password())
                .<Map<String, Object>>map(result -> Map.of(
                        "token", result.token(),
                        "username", result.username(),
                        "role", result.role(),
                        "expiresAt", result.expiresAt().toString()))
                .orElseThrow(() -> new IllegalArgumentException("用户名或密码错误"));
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) {
        return Map.of(
                "username", request.getAttribute(AuthInterceptor.USERNAME_ATTRIBUTE),
                "role", request.getAttribute(AuthInterceptor.ROLE_ATTRIBUTE));
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        authService.logout((String) request.getAttribute(AuthInterceptor.TOKEN_ATTRIBUTE));
        return Map.of("ok", true);
    }

    public record LoginRequest(String username, String password) {
    }
}
