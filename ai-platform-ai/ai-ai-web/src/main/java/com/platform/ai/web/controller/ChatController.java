package com.platform.ai.web.controller;

import com.platform.ai.api.AiCurrentUserProvider;
import com.platform.ai.api.model.AiAnswerScope;
import com.platform.ai.api.model.ChatRequest;
import com.platform.ai.core.service.ChatService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * 对话与会话历史接口。
 *
 * <p>流式接口返回 SseEmitter，由 ChatService 在虚拟线程里推送事件；
 * 其它接口是普通 JSON，统一按当前登录用户校验会话归属。</p>
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final ObjectMapper objectMapper;
    private final AiCurrentUserProvider currentUserProvider;

    public ChatController(ChatService chatService, ObjectMapper objectMapper,
                          AiCurrentUserProvider currentUserProvider) {
        this.chatService = chatService;
        this.objectMapper = objectMapper;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * SSE 流式对话入口。
     *
     * <p>SSE 请求不能把业务异常交给全局异常处理器，否则会往 text/event-stream 里写 JSON。
     * 因此这里直接转成 error 事件。</p>
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody ChatRequest request) {
        String username = currentUserProvider.currentUsername();
        AiAnswerScope scope =
                AiAnswerScope.forAdministrator(currentUserProvider.isAdministrator());
        SseEmitter emitter = new SseEmitter(240_000L);
        SseSink sink = new SseSink(emitter, objectMapper);
        try {
            chatService.stream(username, scope, request, sink);
        } catch (RuntimeException exception) {
            sink.event("error", Map.of("message", exception.getMessage()));
            sink.complete();
        }
        return emitter;
    }

    /**
     * 当前用户的会话列表。
     */
    @GetMapping("/sessions")
    public List<Map<String, Object>> sessions() {
        return chatService.sessions(currentUserProvider.currentUsername());
    }

    /**
     * 会话消息；服务层会先校验会话属于当前用户。
     */
    @GetMapping("/sessions/{sessionId}/messages")
    public List<Map<String, Object>> messages(@PathVariable long sessionId) {
        return chatService.messages(currentUserProvider.currentUsername(), sessionId);
    }

    /**
     * 删除会话，消息和引用由数据库外键级联删除。
     */
    @DeleteMapping("/sessions/{sessionId}")
    public Map<String, Object> delete(@PathVariable long sessionId) {
        chatService.deleteSession(currentUserProvider.currentUsername(), sessionId);
        return Map.of("ok", true);
    }

    /**
     * 把服务层事件适配成 SSE 的 event/data 两行；连接断开时只忽略，不打断生成线程。
     */
    private record SseSink(SseEmitter emitter, ObjectMapper objectMapper) implements ChatService.ChatEventSink {

        @Override
        public void event(String name, Object data) {
            try {
                emitter.send(SseEmitter.event().name(name).data(objectMapper.writeValueAsString(data)));
            } catch (IOException | IllegalStateException exception) {
                // 连接已断开时不再打断生成线程。
            }
        }

        @Override
        public void complete() {
            emitter.complete();
        }
    }
}
