package com.query.ai.web;

import com.platform.ai.api.AiCurrentUserProvider;
import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import com.query.ai.service.Nl2SqlService;
import com.query.ai.service.QueryEventSink;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 自然语言取数入口。
 *
 * <p>普通登录用户可用；原始 SQL 调试接口仍是管理员专用。</p>
 */
@RestController
@RequestMapping("/api/query")
public class NlQueryController {

    private static final Logger log = LoggerFactory.getLogger(NlQueryController.class);

    private final Nl2SqlService nl2SqlService;

    private final AiCurrentUserProvider currentUserProvider;

    private final ObjectMapper objectMapper;

    private final QueryProperties properties;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public NlQueryController(Nl2SqlService nl2SqlService,
                             AiCurrentUserProvider currentUserProvider,
                             ObjectMapper objectMapper, QueryProperties properties) {
        this.nl2SqlService = nl2SqlService;
        this.currentUserProvider = currentUserProvider;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * 非流式提问 → 完整结果。
     */
    @PostMapping("/ask")
    public NlQueryResponse ask(@RequestBody NlQueryRequest request) {
        return nl2SqlService.ask(currentUserProvider.currentUsername(), request);
    }

    /**
     * 流式取数：session → plan → sql → guard → rows/chart/summary → audit → done。
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody NlQueryRequest request) {
        String username = currentUserProvider.currentUsername();
        SseEmitter emitter = new SseEmitter(
                properties.getQuery().getStreamTimeoutSeconds() * 1000L);
        SseSink sink = new SseSink(emitter, objectMapper);
        executor.execute(() -> {
            try {
                nl2SqlService.stream(username, request, sink);
            } catch (QueryException exception) {
                sink.event("error", errorPayload(exception.getCode(), exception.getMessage(),
                        exception.getStage(), exception.isRetryable()));
            } catch (RuntimeException exception) {
                log.error("流式取数未预期异常", exception);
                sink.event("error", errorPayload("INTERNAL_ERROR", "服务内部错误，请联系管理员",
                        "internal", false));
            } finally {
                sink.complete();
            }
        });
        return emitter;
    }

    private Map<String, Object> errorPayload(String code, String message, String stage,
                                             boolean retryable) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("errorCode", code);
        payload.put("message", message == null ? "请求失败" : message);
        payload.put("stage", stage);
        payload.put("retryable", retryable);
        return payload;
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    /**
     * 把事件写成 SSE 的 event/data 两行；断连时只忽略，不打断生成线程。
     */
    private record SseSink(SseEmitter emitter, ObjectMapper objectMapper) implements QueryEventSink {

        @Override
        public void event(String name, Object data) {
            try {
                emitter.send(SseEmitter.event().name(name)
                        .data(objectMapper.writeValueAsString(data)));
            } catch (Exception exception) {
                // 客户端断开后不再推送。
            }
        }

        void complete() {
            emitter.complete();
        }
    }
}
