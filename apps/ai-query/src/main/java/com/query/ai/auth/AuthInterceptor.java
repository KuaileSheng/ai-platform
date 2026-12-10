package com.query.ai.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * 校验请求 token，并把当前用户与角色放入 request attribute。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String USERNAME_ATTRIBUTE = "ai-query-username";

    public static final String ROLE_ATTRIBUTE = "ai-query-role";

    public static final String TOKEN_ATTRIBUTE = "ai-query-token";

    private final AuthService authService;

    public AuthInterceptor(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String token = token(request);
        var user = authService.authenticate(token);
        if (user.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"errorCode\":\"AUTH_REQUIRED\","
                    + "\"message\":\"未登录或登录已过期\","
                    + "\"stage\":\"auth\",\"retryable\":false}");
            return false;
        }
        request.setAttribute(USERNAME_ATTRIBUTE, user.get().username());
        request.setAttribute(ROLE_ATTRIBUTE, user.get().role());
        request.setAttribute(TOKEN_ATTRIBUTE, token);
        return true;
    }

    private String token(HttpServletRequest request) {
        String header = request.getHeader("X-Auth-Token");
        if (header != null && !header.isBlank()) {
            return header.trim();
        }
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return authorization.substring(7).trim();
        }
        return null;
    }
}
