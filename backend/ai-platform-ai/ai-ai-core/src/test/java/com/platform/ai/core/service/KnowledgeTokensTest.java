package com.platform.ai.core.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KnowledgeTokensTest {

    @Test
    void shouldSplitChineseIntoOverlappingBigrams() {
        var tokens = KnowledgeTokens.queryTokens("新增订单");
        assertTrue(tokens.contains("新增"));
        assertTrue(tokens.contains("增订"));
        assertTrue(tokens.contains("订单"));
    }

    @Test
    void shouldBuildOrTsQuery() {
        String tsQuery = KnowledgeTokens.tsQuery("新增订单");
        assertTrue(tsQuery.contains("新增"));
        assertTrue(tsQuery.contains("增订"));
        assertTrue(tsQuery.contains("订单"));
        assertTrue(tsQuery.contains(" | "));
    }

    @Test
    void shouldReturnNullForBlankQuery() {
        assertNull(KnowledgeTokens.tsQuery("   "));
    }
}
