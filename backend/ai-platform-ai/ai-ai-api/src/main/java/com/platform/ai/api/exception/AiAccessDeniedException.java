package com.platform.ai.api.exception;

/**
 * 当前用户无权执行该 AI 管理操作。
 */
public class AiAccessDeniedException extends RuntimeException {

    public AiAccessDeniedException(String message) {
        super(message);
    }
}
