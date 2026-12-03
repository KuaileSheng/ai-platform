package com.platform.ai.api.model;

import java.time.Instant;

public record ChatSession(long id, String title, long expertId, Instant updatedAt) {
}
