package com.query.ai.eval;

import com.query.ai.execute.QueryResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 结果集比对器：按语义列名映射，默认行序不敏感；数值允许容差。
 */
@Component
public class ResultComparator {

    public Comparison compare(EvalCase.EvalExpected expected,
                              List<QueryResult.ColumnInfo> actualColumns,
                              List<Map<String, Object>> actualRows,
                              boolean actualTruncated) {
        if (actualTruncated) {
            return new Comparison(false, "实际结果被截断，无法判断完整性");
        }
        if (expected.columns().isEmpty()) {
            return actualRows.isEmpty()
                    ? new Comparison(true, "OK")
                    : new Comparison(false, "期望空结果，实际返回 " + actualRows.size() + " 行");
        }
        Map<String, String> mapping = columnMapping(expected.columns(), actualColumns);
        if (mapping == null) {
            return new Comparison(false, "结果列与期望列不匹配");
        }
        List<Map<String, Object>> normalizedActual = new ArrayList<>();
        for (Map<String, Object> row : actualRows) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            for (String expectedColumn : expected.columns()) {
                normalized.put(expectedColumn, row.get(mapping.get(expectedColumn)));
            }
            normalizedActual.add(normalized);
        }
        if (expected.rows().size() != normalizedActual.size()) {
            return new Comparison(false, "行数不一致：期望 " + expected.rows().size()
                    + "，实际 " + normalizedActual.size());
        }
        List<Boolean> used = new ArrayList<>();
        normalizedActual.forEach(row -> used.add(false));
        for (int index = 0; index < expected.rows().size(); index++) {
            Map<String, Object> expectedRow = expected.rows().get(index);
            boolean matched = false;
            for (int actualIndex = 0; actualIndex < normalizedActual.size(); actualIndex++) {
                if (used.get(actualIndex)) {
                    continue;
                }
                if (rowEquals(expectedRow, normalizedActual.get(actualIndex),
                        expected.numericTolerance())) {
                    used.set(actualIndex, true);
                    if (expected.orderMatters()) {
                        // 有序模式必须逐行匹配，不能跳到后面的行。
                        matched = actualIndex == index;
                        if (!matched) {
                            return new Comparison(false, "第 " + (index + 1) + " 行顺序不一致");
                        }
                    } else {
                        matched = true;
                    }
                    break;
                }
            }
            if (!matched) {
                return new Comparison(false, "第 " + (index + 1) + " 行结果不一致");
            }
        }
        return new Comparison(true, "OK");
    }

    private Map<String, String> columnMapping(List<String> expectedColumns,
                                              List<QueryResult.ColumnInfo> actualColumns) {
        Map<String, String> mapping = new LinkedHashMap<>();
        List<String> actualNames = actualColumns.stream().map(QueryResult.ColumnInfo::name).toList();
        Set<String> used = new HashSet<>();
        for (int index = 0; index < expectedColumns.size(); index++) {
            String expected = expectedColumns.get(index);
            String actual = findIgnoreCase(actualNames, expected);
            if (actual == null) {
                // 只有列数完全一致时才允许按位置兜底，且同一实际列不能被映射两次。
                if (actualNames.size() != expectedColumns.size()) {
                    return null;
                }
                actual = actualNames.get(index);
            }
            if (actual == null || !used.add(actual)) {
                return null;
            }
            mapping.put(expected, actual);
        }
        return mapping;
    }

    private String findIgnoreCase(List<String> names, String target) {
        for (String name : names) {
            if (name != null && name.equalsIgnoreCase(target)) {
                return name;
            }
        }
        return null;
    }

    private boolean rowEquals(Map<String, Object> expected, Map<String, Object> actual,
                              double tolerance) {
        for (Map.Entry<String, Object> entry : expected.entrySet()) {
            Object expectedValue = entry.getValue();
            Object actualValue = actual.get(entry.getKey());
            if (expectedValue instanceof Number expectedNumber
                    && actualValue instanceof Number actualNumber) {
                if (Math.abs(expectedNumber.doubleValue() - actualNumber.doubleValue()) > tolerance) {
                    return false;
                }
            } else if (!Objects.equals(
                    expectedValue == null ? null : String.valueOf(expectedValue).toLowerCase(Locale.ROOT),
                    actualValue == null ? null : String.valueOf(actualValue).toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }

    public record Comparison(boolean matched, String reason) {
    }
}
