package com.platform.ai.api.model;

import java.time.Instant;

public record ChatMessage(long id, String role, String content, String modelName,
                          String errorMessage, Instant createdAt) {
}
