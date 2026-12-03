package com.platform.ai.core.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 多知识库检索 SQL 拼接。
 */
class KnowledgeServiceTest {

    @Test
    void baseFilterMustNotStickToOrderBy() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());
        KnowledgeService service = new KnowledgeService(jdbc, new KnowledgeParser());

        service.search("订单", 1L, 5);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("and d.base_id = ? order by"),
                "baseId 条件与 order by 之间必须有空格");
    }

    @Test
    void singleConceptQueryAllowsOneTokenMatch() {
        List<String> tokens = KnowledgeTokens.queryTokens("订单");
        int required = requiredMatches("订单");

        assertTrue(KnowledgeService.isRelevant(tokens, "订单 操作 手册", required));
    }

    @Test
    void weatherQuestionMustNotMatchOnlyHangzhou() {
        List<String> tokens = KnowledgeTokens.queryTokens("杭州天气怎么样");
        int required = requiredMatches("杭州天气怎么样");

        assertFalse(KnowledgeService.isRelevant(tokens, "杭州一厂 订单 操作 手册", required),
                "只命中“杭州”不代表问题与资料相关");
    }

    private static int requiredMatches(String query) {
        int core = KnowledgeTokens.coreTokens(query).size();
        return Math.min(3, Math.max(1, (core + 1) / 2));
    }

    @Test
    void enterpriseQuestionStillMatchesPhraseTokens() {
        List<String> tokens = KnowledgeTokens.queryTokens("新增订单怎么操作");
        int required = requiredMatches("新增订单怎么操作");

        assertTrue(KnowledgeService.isRelevant(
                tokens, "新增 增订 订单 单怎 怎么 么操 操作", required));
    }
}
