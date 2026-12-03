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
        return currentRequest()
                .map(request -> request.getAttribute(AuthInterceptor.USERNAME_ATTRIBUTE))
                .map(Object::toString)
                .orElse("anonymous");
    }

    @Override
    public boolean isAdministrator() {
        return currentRequest()
                .map(request -> request.getAttribute(AuthInterceptor.ROLE_ATTRIBUTE))
                .map(Object::toString)
                .filter(AuthService.ROLE_ADMIN::equals)
                .isPresent();
    }

    private java.util.Optional<HttpServletRequest> currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletRequestAttributes) {
            return java.util.Optional.of(servletRequestAttributes.getRequest());
        }
        return java.util.Optional.empty();
    }
}
