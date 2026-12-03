package com.platform.ai.core.service;

import com.platform.ai.api.model.ModelConfig;
import com.platform.ai.api.model.Provider;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

/**
 * 按数据库里的供应商配置构建 Spring AI ChatModel。
 *
 * <p>OpenAI 兼容和 Anthropic 两套协议的 options 类型不同，统一在这里绑定，
 * 业务侧只面对 ChatModel 和 ToolCallback。</p>
 */
@Service
public class ChatModelFactory {

    /**
     * 根据供应商协议构建模型，并把本轮工具回调绑定到模型 options。
     *
     * <p>OpenAI 兼容和 Anthropic 的 options 具体类型不同，必须在工厂内完成绑定；
     * Anthropic 的 Base URL 以 /v1 结尾时要先剥掉，SDK 会自己追加 /v1/messages。</p>
     *
     * @param provider      供应商配置
     * @param model         模型配置
     * @param toolCallbacks 本轮可用工具，可为空
     * @param timeout       单次请求超时
     * @return 可调用 call/stream 的模型
     */
    public ChatModel build(Provider provider, ModelConfig model, List<ToolCallback> toolCallbacks,
                           Duration timeout) {
        String baseUrl = provider.baseUrl() == null ? "" : provider.baseUrl().trim().replaceAll("/+$", "");
        String apiKey = provider.apiKey() == null ? "" : provider.apiKey().trim();
        List<ToolCallback> callbacks = toolCallbacks == null ? List.of() : toolCallbacks;

        if ("anthropic".equalsIgnoreCase(provider.apiType())) {
            // Anthropic SDK 会自行追加 /v1/messages，Base URL 以 /v1 结尾时要先剥掉。
            String anthropicBase = baseUrl.endsWith("/v1")
                    ? baseUrl.substring(0, baseUrl.length() - 3) : baseUrl;
            AnthropicChatOptions.Builder options = AnthropicChatOptions.builder()
                    .baseUrl(anthropicBase)
                    .apiKey(apiKey)
                    .model(model.modelId())
                    .timeout(timeout)
                    .maxRetries(0);
            if (model.maxOutputTokens() != null && model.maxOutputTokens() > 0) {
                options.maxTokens(model.maxOutputTokens());
            }
            if (!callbacks.isEmpty()) {
                options.toolCallbacks(callbacks);
            }
            return AnthropicChatModel.builder().options(options.build()).build();
        }

        OpenAiChatOptions.Builder options = OpenAiChatOptions.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .model(model.modelId())
                .timeout(timeout)
                .maxRetries(0);
        if (model.maxOutputTokens() != null && model.maxOutputTokens() > 0) {
            options.maxTokens(model.maxOutputTokens());
        }
        if (!callbacks.isEmpty()) {
            options.toolCallbacks(callbacks);
        }
        return OpenAiChatModel.builder().options(options.build()).build();
    }
}
