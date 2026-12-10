package com.query.ai.web;

import com.query.ai.error.QueryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一错误返回：稳定错误码 + 用户可读消息，不暴露堆栈和底层 SQL 异常。
 *
 * <p>显式声明最高优先级，避免和框架的全局异常处理器按注册顺序竞争；
 * 同时覆盖 auth 包，保证登录失败与业务错误使用同一套响应结构。</p>
 */
@RestControllerAdvice(basePackages = {"com.query.ai.web", "com.query.ai.auth"})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class QueryExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(QueryExceptionHandler.class);

    @ExceptionHandler(QueryException.class)
    public ResponseEntity<Map<String, Object>> handleQuery(QueryException exception) {
        return ResponseEntity.status(statusOf(exception.getCode())).body(errorBody(
                exception.getCode(), exception.getMessage(), exception.getStage(),
                exception.isRetryable()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorBody(
                "INVALID_REQUEST", "请求体无法解析，请检查 JSON 格式与字段类型", "input", false));
    }

    @ExceptionHandler({ServletRequestBindingException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Map<String, Object>> handleBinding(Exception exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorBody(
                "INVALID_REQUEST", "请求参数不合法", "input", false));
    }

    /**
     * 保留 Spring MVC 自身抛出的 4xx/5xx 状态，避免被兜底逻辑改成 500。
     */
    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<Map<String, Object>> handleSpringError(ErrorResponseException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        HttpStatus resolved = status == null ? HttpStatus.BAD_REQUEST : status;
        return ResponseEntity.status(resolved).body(errorBody(
                "HTTP_ERROR", "请求处理失败", "input", false));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleArgument(IllegalArgumentException exception) {
        // 参数类异常可能来自内部库/配置校验，不把原始 message 直接回给客户端。
        log.warn("取数接口参数异常: {}", exception.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorBody(
                "INVALID_REQUEST", "请求参数不合法", "input", false));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception exception) {
        log.error("取数接口未预期异常", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorBody(
                "INTERNAL_ERROR", "服务内部错误，请联系管理员", "internal", false));
    }

    private HttpStatus statusOf(String code) {
        return switch (code) {
            case "AUTH_FAILED", "AUTH_REQUIRED" -> HttpStatus.UNAUTHORIZED;
            case "FORBIDDEN", "SQL_FORBIDDEN_STATEMENT", "SQL_PERMISSION_DENIED" -> HttpStatus.FORBIDDEN;
            case "DATASOURCE_UNAVAILABLE", "DATASOURCE_DISABLED" -> HttpStatus.SERVICE_UNAVAILABLE;
            case "SQL_TIMEOUT" -> HttpStatus.GATEWAY_TIMEOUT;
            case "SQL_EXECUTION_FAILED", "SQL_EXPLAIN_FAILED", "SCOPE_RESOLVE_FAILED" ->
                    HttpStatus.INTERNAL_SERVER_ERROR;
            default -> HttpStatus.BAD_REQUEST;
        };
    }

    private Map<String, Object> errorBody(String code, String message, String stage, boolean retryable) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("errorCode", code);
        body.put("message", message == null ? "请求失败" : message);
        body.put("stage", stage);
        body.put("retryable", retryable);
        return body;
    }
}
