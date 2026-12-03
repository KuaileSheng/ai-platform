package com.platform.ai.api.model;

public record ModelConfig(long id, String modelId, String name, Integer maxOutputTokens) {
}
