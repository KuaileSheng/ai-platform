package com.query.ai.nlsql;

import com.query.ai.error.QueryException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SqlResponseParserTest {

    private final SqlResponseParser parser = new SqlResponseParser(new ObjectMapper());

    @Test
    void parsesJsonInsideMarkdownFence() {
        GeneratedSql generated = parser.parse("""
                ```json
                {
                  "needClarification": false,
                  "sql": "select sum(output_qty) from demo_mes.mes_production_record;",
                  "explanation": "汇总产量",
                  "assumptions": ["昨天=2026-12-09"],
                  "chart": {"type": "bar", "x": "factory", "y": ["output_qty"]}
                }
                ```
                """);

        assertThat(generated.needClarification()).isFalse();
        assertThat(generated.sql()).isEqualTo(
                "select sum(output_qty) from demo_mes.mes_production_record");
        assertThat(generated.assumptions()).containsExactly("昨天=2026-12-09");
        assertThat(generated.chart()).containsEntry("type", "bar");
    }

    @Test
    void parsesClarification() {
        GeneratedSql generated = parser.parse("""
                {"needClarification":true,"clarificationQuestion":"时间范围是？","sql":""}
                """);

        assertThat(generated.needClarification()).isTrue();
        assertThat(generated.clarificationQuestion()).isEqualTo("时间范围是？");
    }

    @Test
    void rejectsOutputWithoutSql() {
        assertThatThrownBy(() -> parser.parse("{\"needClarification\":false}"))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("MODEL_INVALID_OUTPUT");
    }

    @Test
    void rejectsNonJson() {
        assertThatThrownBy(() -> parser.parse("抱歉，我无法完成"))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("MODEL_INVALID_OUTPUT");
    }
}
