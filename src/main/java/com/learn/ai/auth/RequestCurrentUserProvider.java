package com.learn.ai.auth;

import com.platform.ai.api.AiCurrentUserProvider;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 把 ai-learn 的请求 token 用户适配成框架的当前用户 SPI。
 */
@Component
public class RequestCurrentUserProvider implements AiCurrentUserProvider {

    @Override
    public String currentUsername() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletRequestAttributes) {
            HttpServletRequest request = servletRequestAttributes.getRequest();
            Object username = request.getAttribute(AuthInterceptor.USERNAME_ATTRIBUTE);
            if (username != null) {
                return username.toString();
            }
        }
        return "anonymous";
    }
}
