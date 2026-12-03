package com.platform.ai.core.service;

import com.platform.ai.core.config.AiPlatformProperties;
import com.platform.ai.api.model.ModelConfig;
import com.platform.ai.api.model.Provider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 模型供应商与模型目录。
 *
 * <p>学习项目只保留一个默认供应商和一个默认模型；生产实现会按租户/应用维护多条记录。
 * 环境变量用于首次启动播种，页面设置用于运行时修改，二者最终都落到数据库。</p>
 */
@Service
public class ProviderService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProviderService.class);

    private final JdbcTemplate jdbc;
    private final AiPlatformProperties properties;
    private final ChatModelFactory modelFactory;

    public ProviderService(JdbcTemplate jdbc, AiPlatformProperties properties, ChatModelFactory modelFactory) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.modelFactory = modelFactory;
    }

    /**
     * 首次启动时用环境变量播种默认供应商和模型；已有数据不覆盖。
     */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AiPlatformProperties ai = properties;
        Integer count = jdbc.queryForObject("select count(*) from ai_provider", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        jdbc.update("""
                insert into ai_provider (provider_code, provider_name, api_type, base_url, api_key, default_flag)
                values (?, ?, ?, ?, ?, true)
                """, ai.getProviderCode(), ai.getProviderName(), ai.getApiType(), ai.getBaseUrl(), ai.getApiKey());
        Long providerId = jdbc.queryForObject(
                "select id from ai_provider where provider_code = ?", Long.class, ai.getProviderCode());
        jdbc.update("""
                insert into ai_model (provider_id, model_id, model_name, max_output_tokens, default_flag)
                values (?, ?, ?, ?, true)
                """, providerId, ai.getModel(), ai.getModel(), ai.getMaxOutputTokens());
    }

    /**
     * 取默认供应商；没有任何配置时抛出业务异常，由 Controller 转成可读提示。
     */
    public Provider getDefaultProvider() {
        List<Provider> providers = jdbc.query("""
                        select id, provider_code, provider_name, api_type, base_url, api_key
                        from ai_provider order by default_flag desc, id limit 1
                        """,
                (rs, rowNum) -> new Provider(rs.getLong("id"), rs.getString("provider_code"),
                        rs.getString("provider_name"), rs.getString("api_type"),
                        rs.getString("base_url"), rs.getString("api_key")));
        if (providers.isEmpty()) {
            throw new IllegalArgumentException("还没有配置模型供应商，请先在“设置”里保存");
        }
        return providers.getFirst();
    }

    /**
     * 优先使用专家指定的模型；没有指定或找不到时回退供应商的默认模型。
     */
    public ModelConfig getModel(Provider provider, String requestedModel) {
        String modelId = requestedModel == null || requestedModel.isBlank()
                ? null : requestedModel.trim();
        List<ModelConfig> models;
        if (modelId != null) {
            models = jdbc.query("""
                            select id, model_id, model_name, max_output_tokens
                            from ai_model where provider_id = ? and model_id = ? limit 1
                            """,
                    (rs, rowNum) -> new ModelConfig(rs.getLong("id"), rs.getString("model_id"),
                            rs.getString("model_name"), (Integer) rs.getObject("max_output_tokens")),
                    provider.id(), modelId);
            if (!models.isEmpty()) {
                return models.getFirst();
            }
        }
        models = jdbc.query("""
                        select id, model_id, model_name, max_output_tokens
                        from ai_model where provider_id = ? order by default_flag desc, id limit 1
                        """,
                (rs, rowNum) -> new ModelConfig(rs.getLong("id"), rs.getString("model_id"),
                        rs.getString("model_name"), (Integer) rs.getObject("max_output_tokens")),
                provider.id());
        if (models.isEmpty()) {
            throw new IllegalArgumentException("当前供应商下没有模型，请先在“设置”里保存模型");
        }
        return models.getFirst();
    }

    /**
     * 返回设置页需要的供应商视图，只暴露 hasApiKey，不回显密钥明文。
     */
    public Map<String, Object> view() {
        Provider provider = getDefaultProvider();
        ModelConfig model = getModel(provider, null);
        return Map.of(
                "providerCode", provider.code(),
                "providerName", provider.name(),
                "apiType", provider.apiType(),
                "baseUrl", provider.baseUrl(),
                "hasApiKey", provider.apiKey() != null && !provider.apiKey().isBlank(),
                "model", model.modelId(),
                "maxOutputTokens", model.maxOutputTokens() == null ? 2048 : model.maxOutputTokens());
    }

    /**
     * 用当前表单值做一次最小模型调用，不写入数据库。
     *
     * <p>用于页面“测试连接”：能拿到任意非空回复即视为配置可用。
     * apiKey 为空时沿用数据库里已保存的密钥，避免页面无法回显密钥后无法测试。</p>
     */
    public TestResult test(String providerName, String apiType, String baseUrl, String apiKey,
                           String modelId, Integer maxOutputTokens) {
        Provider current = getDefaultProvider();
        String resolvedBaseUrl = blankToDefault(baseUrl, current.baseUrl());
        String resolvedApiType = blankToDefault(apiType, current.apiType());
        String resolvedKey = apiKey == null || apiKey.isBlank() ? current.apiKey() : apiKey.trim();
        ModelConfig currentModel = getModel(current, modelId);
        String resolvedModel = blankToDefault(modelId, currentModel.modelId());

        Provider testProvider = new Provider(current.id(), current.code(),
                blankToDefault(providerName, current.name()), resolvedApiType, resolvedBaseUrl, resolvedKey);
        // 测试只生成很短的内容，降低费用和等待时间。
        ModelConfig testModel = new ModelConfig(currentModel.id(), resolvedModel, resolvedModel, 32);
        long start = System.currentTimeMillis();
        log.info("测试模型连接 apiType={} baseUrl={} model={}",
                resolvedApiType, resolvedBaseUrl, resolvedModel);
        ChatModel chatModel = modelFactory.build(testProvider, testModel, List.of(), Duration.ofSeconds(20));
        ChatResponse response = chatModel.call(new Prompt(new UserMessage("请只回复：OK")));
        String reply = response == null || response.getResult() == null
                || response.getResult().getOutput() == null
                ? null : response.getResult().getOutput().getText();
        if (reply == null || reply.isBlank()) {
            throw new IllegalStateException("模型返回为空，请检查模型标识和接口地址");
        }
        long latency = System.currentTimeMillis() - start;
        log.info("模型连接成功 model={} 耗时={}ms 返回={}", resolvedModel, latency, reply.trim());
        return new TestResult(true, latency, reply.trim(), resolvedModel);
    }

    /**
     * 保存默认供应商和模型；apiKey 为空表示沿用原密钥。
     */
    @Transactional
    public void save(String providerName, String apiType, String baseUrl, String apiKey,
                     String modelId, Integer maxOutputTokens) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("接口地址不能为空");
        }
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("模型标识不能为空");
        }
        Provider current = getDefaultProvider();
        String key = apiKey == null || apiKey.isBlank() ? current.apiKey() : apiKey.trim();
        jdbc.update("""
                        update ai_provider set provider_name = ?, api_type = ?, base_url = ?, api_key = ?
                        where id = ?
                        """,
                blankToDefault(providerName, "Default Provider"),
                blankToDefault(apiType, "openai"), baseUrl.trim(), key, current.id());
        jdbc.update("""
                        insert into ai_model (provider_id, model_id, model_name, max_output_tokens, default_flag)
                        values (?, ?, ?, ?, true)
                        on conflict (provider_id, model_id)
                        do update set model_name = excluded.model_name,
                                      max_output_tokens = excluded.max_output_tokens,
                                      default_flag = true
                        """,
                current.id(), modelId.trim(), modelId.trim(), maxOutputTokens);
        jdbc.update("update ai_model set default_flag = (model_id = ?) where provider_id = ?",
                modelId.trim(), current.id());
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    public record TestResult(boolean ok, long latencyMs, String reply, String model) {
    }
}
