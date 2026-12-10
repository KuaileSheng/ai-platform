package com.query.ai.error;

/**
 * 取数流水线的可预期失败。
 *
 * <p>code 是稳定错误码，前端、审计和评测都依赖它；message 面向用户，
 * 不包含 SQL 异常堆栈、连接串或凭据。</p>
 */
public class QueryException extends RuntimeException {

    private final String code;

    private final String stage;

    private final boolean retryable;

    public QueryException(String code, String stage, String message) {
        this(code, stage, message, false);
    }

    public QueryException(String code, String stage, String message, boolean retryable) {
        this(code, stage, message, retryable, null);
    }

    public QueryException(String code, String stage, String message, boolean retryable,
                          Throwable cause) {
        super(message, cause);
        this.code = code;
        this.stage = stage;
        this.retryable = retryable;
    }

    public String getCode() {
        return code;
    }

    public String getStage() {
        return stage;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
