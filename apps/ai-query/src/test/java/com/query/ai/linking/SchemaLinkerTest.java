package com.query.ai.linking;

import com.query.ai.catalog.CatalogService;
import com.query.ai.catalog.CatalogView;
import com.query.ai.catalog.ColumnMeta;
import com.query.ai.catalog.DimensionMeta;
import com.query.ai.catalog.JoinHintMeta;
import com.query.ai.catalog.MetricMeta;
import com.query.ai.catalog.TableMeta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SchemaLinkerTest {

    private CatalogService catalogService;

    private SchemaLinker linker;

    private final TableMeta production = new TableMeta(1, "demo_mes", "mes_production_record",
            "生产记录", "每日每班次生产记录事实表", "factory_id", List.of(
            new ColumnMeta("factory_id", "工厂", "int4", "工厂，用于行级权限", List.of()),
            new ColumnMeta("output_qty", "产量", "int4", "产出数量", List.of("产出")),
            new ColumnMeta("good_qty", "良品数", "int4", "良品数量", List.of()),
            new ColumnMeta("defect_qty", "次品数", "int4", "次品数量", List.of()),
            new ColumnMeta("production_date", "生产日期", "date", "业务生产日期", List.of("日期"))));

    private final TableMeta workOrder = new TableMeta(2, "demo_mes", "mes_work_order",
            "工单", "生产工单表", "factory_id", List.of(
            new ColumnMeta("order_no", "工单号", "varchar", "工单号", List.of()),
            new ColumnMeta("status", "状态", "varchar", "工单状态", List.of())));

    private final TableMeta factory = new TableMeta(3, "demo_mes", "mes_factory",
            "工厂", "工厂维度表", null, List.of(
            new ColumnMeta("name", "工厂名称", "varchar", "工厂名称", List.of())));

    @BeforeEach
    void setUp() {
        catalogService = mock(CatalogService.class);
        linker = new SchemaLinker(catalogService);
        CatalogView catalog = new CatalogView(
                List.of(production, workOrder, factory),
                List.of(new MetricMeta(1, "yield_rate", "良率", "良品数除以产出数量",
                        "sum(good_qty)::numeric / nullif(sum(output_qty), 0)",
                        "demo_mes.mes_production_record", "record", "production_date", "%",
                        false, 1, List.of("合格率"))),
                List.of(new DimensionMeta(1, "factory", "工厂", "demo_mes.mes_factory.name",
                        "工厂维度", List.of("厂区"))),
                List.of(new JoinHintMeta("demo_mes.mes_production_record",
                        "demo_mes.mes_factory", "mes_production_record.factory_id = mes_factory.id",
                        "MANY_TO_ONE", "生产记录属于工厂")));
        when(catalogService.load("demo")).thenReturn(catalog);
    }

    @Test
    void linksMetricAndBaseTable() {
        LinkResult result = linker.link("demo", "本月一厂的良率是多少？");

        assertThat(result.metrics()).extracting(MetricMeta::code).contains("yield_rate");
        assertThat(result.tables()).extracting(TableMeta::qualifiedName)
                .contains("demo_mes.mes_production_record");
        assertThat(result.confidence()).isEqualTo("HIGH");
        assertThat(result.ambiguityReasons()).isEmpty();
    }

    @Test
    void flagsAmbiguousRecentQuestion() {
        LinkResult result = linker.link("demo", "最近良率怎么样？");

        assertThat(result.metrics()).extracting(MetricMeta::code).contains("yield_rate");
        assertThat(result.ambiguityReasons()).isNotEmpty();
        assertThat(result.ambiguityReasons()).anyMatch(item -> item.contains("最近"));
    }

    @Test
    void linksWorkOrderByDescription() {
        LinkResult result = linker.link("demo", "二厂当前在产的工单有哪些？");

        assertThat(result.tables()).extracting(TableMeta::qualifiedName)
                .contains("demo_mes.mes_work_order");
        assertThat(result.ambiguityReasons()).noneMatch(item -> item.contains("时间范围"));
    }

    @Test
    void recognizesMonthWithSpace() {
        LinkResult result = linker.link("demo", "9 月每天一厂的产量趋势");

        assertThat(result.ambiguityReasons()).noneMatch(item -> item.contains("时间范围"));
    }

    @Test
    void fallsBackWhenNothingMatches() {
        LinkResult result = linker.link("demo", "你好");

        assertThat(result.confidence()).isEqualTo("LOW");
        assertThat(result.tables()).hasSize(3);
        assertThat(result.reason()).contains("回退");
    }
}
