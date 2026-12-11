package com.query.ai.eval;

import com.query.ai.execute.QueryResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ResultComparatorTest {

    private final ResultComparator comparator = new ResultComparator();

    @Test
    void matchesByNameIgnoringRowOrder() {
        EvalCase.EvalExpected expected = new EvalCase.EvalExpected("result",
                List.of("factory_name", "output_qty"),
                List.of(Map.of("factory_name", "一厂", "output_qty", 418),
                        Map.of("factory_name", "二厂", "output_qty", 460)),
                false, 0.01, null);
        List<QueryResult.ColumnInfo> columns = List.of(
                new QueryResult.ColumnInfo("output_qty", "int8"),
                new QueryResult.ColumnInfo("factory_name", "varchar"));
        List<Map<String, Object>> actual = List.of(
                Map.of("output_qty", 460, "factory_name", "二厂"),
                Map.of("output_qty", 418, "factory_name", "一厂"));

        assertThat(comparator.compare(expected, columns, actual, false).matched()).isTrue();
    }

    @Test
    void appliesNumericTolerance() {
        EvalCase.EvalExpected expected = new EvalCase.EvalExpected("result",
                List.of("yield_rate"), List.of(Map.of("yield_rate", 0.9562)),
                false, 0.001, null);
        List<QueryResult.ColumnInfo> columns = List.of(new QueryResult.ColumnInfo("yield_rate", "numeric"));

        assertThat(comparator.compare(expected, columns,
                List.of(Map.of("yield_rate", 0.95618)), false).matched()).isTrue();
        assertThat(comparator.compare(expected, columns,
                List.of(Map.of("yield_rate", 0.96)), false).matched()).isFalse();
    }

    @Test
    void rejectsDifferentRowCountAndColumnMapping() {
        EvalCase.EvalExpected expected = new EvalCase.EvalExpected("result",
                List.of("factory_name", "output_qty"),
                List.of(Map.of("factory_name", "一厂", "output_qty", 418)),
                false, 0.01, null);

        assertThat(comparator.compare(expected,
                List.of(new QueryResult.ColumnInfo("factory_name", "varchar"),
                        new QueryResult.ColumnInfo("output_qty", "int8")),
                List.of(), false).matched()).isFalse();
        assertThat(comparator.compare(expected,
                List.of(new QueryResult.ColumnInfo("factory_name", "varchar")),
                List.of(Map.of("factory_name", "一厂")), false).matched()).isFalse();
    }
}
