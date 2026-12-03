package com.platform.ai.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * AI 平台配置。
 *
 * <p>框架只保留通用配置；租户、登录、业务开关由业务仓自己维护。</p>
 */
@ConfigurationProperties(prefix = "ai.platform")
public class AiPlatformProperties {

    private String providerCode = "default";
    private String providerName = "Default Provider";
    private String apiType = "openai";
    private String baseUrl = "https://api.openai.com";
    private String apiKey = "";
    private String model = "gpt-4o-mini";
    private int maxOutputTokens = 2048;
    private int knowledgeTopK = 5;
    private WebSearch webSearch = new WebSearch();

    public String getProviderCode() {
        return providerCode;
    }

    public void setProviderCode(String providerCode) {
        this.providerCode = providerCode;
    }

    public String getProviderName() {
        return providerName;
    }

    public void setProviderName(String providerName) {
        this.providerName = providerName;
    }

    public String getApiType() {
        return apiType;
    }

    public void setApiType(String apiType) {
        this.apiType = apiType;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getMaxOutputTokens() {
        return maxOutputTokens;
    }

    public void setMaxOutputTokens(int maxOutputTokens) {
        this.maxOutputTokens = maxOutputTokens;
    }

    public int getKnowledgeTopK() {
        return knowledgeTopK;
    }

    public void setKnowledgeTopK(int knowledgeTopK) {
        this.knowledgeTopK = knowledgeTopK;
    }

    public WebSearch getWebSearch() {
        return webSearch;
    }

    public void setWebSearch(WebSearch webSearch) {
        this.webSearch = webSearch;
    }

    /**
     * 联网检索配置；默认关闭，业务仓通过环境变量开启并注入密钥。
     */
    public static class WebSearch {

        private boolean enabled = false;
        private String provider = "bocha";
        private String apiKey = "";
        private String baseUrl = "https://api.bochaai.com";
        private int maxResults = 5;
        private Duration timeout = Duration.ofSeconds(8);
        private String freshness = "noLimit";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public int getMaxResults() {
            return maxResults;
        }

        public void setMaxResults(int maxResults) {
            this.maxResults = maxResults;
        }

        public Duration getTimeout() {
            return timeout;
        }

        public void setTimeout(Duration timeout) {
            this.timeout = timeout;
        }

        public String getFreshness() {
            return freshness;
        }

        public void setFreshness(String freshness) {
            this.freshness = freshness;
        }
    }
}
