package com.query.ai.nlsql;

import com.query.ai.catalog.ColumnMeta;
import com.query.ai.catalog.MetricMeta;
import com.query.ai.catalog.TableMeta;
import com.query.ai.config.QueryProperties;
import com.query.ai.linking.LinkResult;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PromptBuilderTest {

    @Test
    void buildsPromptWithContextAndReferenceDate() {
        QueryProperties properties = new QueryProperties();
        PromptBuilder builder = new PromptBuilder(new DefaultResourceLoader(), properties);
        TableMeta table = new TableMeta(1, "demo_mes", "mes_production_record",
                "生产记录", "每日每班次生产记录事实表", "factory_id",
                List.of(new ColumnMeta("output_qty", "产量", "int4", "产出数量", List.of("产出"))));
        MetricMeta metric = new MetricMeta(1, "output_qty", "产量", "产出数量",
                "sum(output_qty)", "demo_mes.mes_production_record", "record",
                "production_date", "件", true, 1, List.of("产出"));
        LinkResult link = new LinkResult("昨天产量", List.of(table), List.of(metric),
                List.of(), List.of(), "HIGH", List.of(), "命中指标");

        String system = builder.systemPrompt();
        String user = builder.firstUserPrompt(link);

        assertThat(system).contains("2026-12-10", "Asia/Shanghai");
        assertThat(user).contains("demo_mes.mes_production_record", "output_qty", "sum(output_qty)");
    }

    @Test
    void includesClarificationContextForFollowUp() {
        QueryProperties properties = new QueryProperties();
        PromptBuilder builder = new PromptBuilder(new DefaultResourceLoader(), properties);
        LinkResult link = new LinkResult("最近 30 天", List.of(), List.of(), List.of(), List.of(),
                "LOW", List.of(), "回退");
        com.query.ai.conversation.PreviousTurn previous =
                new com.query.ai.conversation.PreviousTurn(
                        "哪个产品型号的次品最多？", null, "CLARIFICATION", 0, List.of());

        String prompt = builder.firstUserPrompt(link, previous);

        assertThat(prompt).contains("上一轮系统请求了澄清", "哪个产品型号的次品最多");
    }

    @Test
    void buildsRepairPromptWithFailedSql() {
        QueryProperties properties = new QueryProperties();
        PromptBuilder builder = new PromptBuilder(new DefaultResourceLoader(), properties);
        LinkResult link = new LinkResult("昨天产量", List.of(), List.of(), List.of(), List.of(),
                "LOW", List.of(), "回退");

        String prompt = builder.repairUserPrompt(link, "select nope", "SQL_EXECUTION_FAILED",
                "column nope does not exist");

        assertThat(prompt).contains("select nope", "SQL_EXECUTION_FAILED", "column nope");
    }
}
