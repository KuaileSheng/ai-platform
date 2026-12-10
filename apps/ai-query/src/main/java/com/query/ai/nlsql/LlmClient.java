package com.query.ai.nlsql;

import com.platform.ai.api.model.ModelConfig;
import com.platform.ai.api.model.Provider;
import com.platform.ai.core.service.ChatModelFactory;
import com.platform.ai.core.service.ProviderService;
import com.query.ai.error.QueryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

/**
 * 非流式模型调用门面。
 *
 * <p>复用框架的 ProviderService / ChatModelFactory，兼容 OpenAI 兼容接口与 Anthropic；
 * 本类不绑定具体供应商，也不把 Prompt 写进代码。</p>
 */
@Service
public class LlmClient {

    private static final Logger log = LoggerFactory.getLogger(LlmClient.class);

    private static final Duration TIMEOUT = Duration.ofSeconds(90);

    private final ProviderService providerService;

    private final ChatModelFactory modelFactory;

    public LlmClient(ProviderService providerService, ChatModelFactory modelFactory) {
        this.providerService = providerService;
        this.modelFactory = modelFactory;
    }

    /**
     * 发送一轮 system + user，返回模型文本。
     */
    public String complete(String system, String user) {
        Provider provider = providerService.getDefaultProvider();
        ModelConfig model = providerService.getModel(provider, null);
        ChatModel chatModel = modelFactory.build(provider, model, List.of(), TIMEOUT);
        long start = System.currentTimeMillis();
        try {
            ChatResponse response = chatModel.call(
                    new Prompt(new SystemMessage(system), new UserMessage(user)));
            String text = response == null || response.getResult() == null
                    || response.getResult().getOutput() == null
                    ? null : response.getResult().getOutput().getText();
            if (text == null || text.isBlank()) {
                throw new QueryException("MODEL_ERROR", "generate", "模型返回为空", true);
            }
            log.info("模型生成完成 model={} chars={} durationMs={}", model.modelId(),
                    text.length(), System.currentTimeMillis() - start);
            return text;
        } catch (QueryException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("模型调用失败 model={} message={}", model.modelId(), exception.getMessage());
            throw new QueryException("MODEL_ERROR", "generate",
                    "模型调用失败，请检查供应商配置", true, exception);
        }
    }
}
