package com.query.ai.service;

/**
 * 取数流式事件出口。
 *
 * <p>与框架 ChatService 的 ChatEventSink 思路一致：业务层只发事件，
 * 不关心底层是 SSE、WebSocket 还是测试桩。</p>
 */
public interface QueryEventSink {

    QueryEventSink NOOP = (name, data) -> {
    };

    void event(String name, Object data);
}
