package com.query.ai.linking;

import com.query.ai.catalog.CatalogService;
import com.query.ai.catalog.CatalogView;
import com.query.ai.catalog.ColumnMeta;
import com.query.ai.catalog.DimensionMeta;
import com.query.ai.catalog.JoinHintMeta;
import com.query.ai.catalog.MetricMeta;
import com.query.ai.catalog.TableMeta;
import com.query.ai.error.QueryException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 轻量 Schema Linking。
 *
 * <p>不是向量检索，而是“指标/维度精确命中 + 表注释与列注释的词元重叠 + JOIN 图扩展”。
 * 演示库表少，这已经够用；MES 表多时再替换为全文/向量召回，接口保持不变。</p>
 *
 * <p>输出是给模型生成 SQL 的上下文，不直接执行 SQL。</p>
 */
@Component
public class SchemaLinker {

    private static final int MAX_TABLES = 8;

    private static final int MAX_COLUMNS_PER_TABLE = 12;

    private static final Pattern CONCRETE_TIME = Pattern.compile(
            "今天|昨天|前天|本周|上周|本月|上月|今年|去年|当前|现在|目前"
                    + "|\\d{1,2}\\s*月|\\d{4}-\\d{2}-\\d{2}|近\\s*\\d+\\s*天|最近\\s*\\d+\\s*天");

    private static final Set<String> STOP_GRAMS = Set.of(
            "什么", "多少", "怎么", "哪些", "如何", "可以", "一个", "这个", "那个",
            "我们", "你们", "他们", "现在", "当前", "一下", "帮我", "请问", "是否");

    private final CatalogService catalogService;

    public SchemaLinker(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    /**
     * 根据问题选择相关的表、列、指标、维度和 JOIN 路径。
     */
    public LinkResult link(String datasourceCode, String question) {
        if (question == null || question.isBlank()) {
            throw new QueryException("INVALID_QUESTION", "link", "问题不能为空");
        }
        CatalogView catalog = catalogService.load(datasourceCode);
        if (catalog.tables().isEmpty()) {
            throw new QueryException("SCHEMA_LINK_EMPTY", "link",
                    "目录为空，请先同步 Catalog（POST /api/query/catalog/sync）");
        }

        Map<String, Integer> tableScores = new LinkedHashMap<>();
        List<MetricMeta> matchedMetrics = new ArrayList<>();
        List<DimensionMeta> matchedDimensions = new ArrayList<>();

        for (MetricMeta metric : catalog.metrics()) {
            int score = nameScore(question, metric.name(), metric.synonyms());
            if (score > 0) {
                matchedMetrics.add(metric);
                if (metric.baseTable() != null) {
                    addScore(tableScores, metric.baseTable(), 100 + score);
                }
            }
        }

        for (DimensionMeta dimension : catalog.dimensions()) {
            int score = nameScore(question, dimension.name(), dimension.synonyms());
            if (score > 0) {
                matchedDimensions.add(dimension);
                addScore(tableScores, tableOf(dimension.columnRef()), 40 + score);
            }
        }

        for (TableMeta table : catalog.tables()) {
            int score = textScore(question, table.displayName(), table.description());
            for (ColumnMeta column : table.columns()) {
                // 行级权限列和外键列（*_id）不参与选表：否则“工厂/产线”会把所有事实表都拉进来。
                if ((table.rowScopeColumn() != null
                        && table.rowScopeColumn().equalsIgnoreCase(column.name()))
                        || column.name().toLowerCase(Locale.ROOT).endsWith("_id")) {
                    continue;
                }
                int columnScore = textScore(question, column.displayName(), column.description(),
                        column.name());
                if (columnScore > 0) {
                    score = Math.max(score, columnScore / 2);
                }
            }
            addScore(tableScores, table.qualifiedName(), score);
        }

        boolean fallback = tableScores.values().stream().noneMatch(score -> score > 0);
        List<String> orderedNames;
        if (fallback) {
            orderedNames = catalog.tables().stream()
                    .map(TableMeta::qualifiedName)
                    .limit(MAX_TABLES)
                    .toList();
        } else {
            orderedNames = tableScores.entrySet().stream()
                    .filter(entry -> entry.getValue() > 0)
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .map(Map.Entry::getKey)
                    .limit(MAX_TABLES)
                    .toList();
        }

        Set<String> selected = new LinkedHashSet<>(orderedNames);
        List<JoinHintMeta> joinHints = new ArrayList<>();
        for (JoinHintMeta hint : catalog.joinHints()) {
            boolean touches = selected.contains(hint.leftTable())
                    || selected.contains(hint.rightTable());
            if (!touches) {
                continue;
            }
            joinHints.add(hint);
            // 只沿“事实表 → 维度表”方向扩展，避免从生产记录反向把次品、停机等事实表拉进来。
            if (selected.size() < MAX_TABLES && selected.contains(hint.leftTable())) {
                selected.add(hint.rightTable());
            }
        }

        Map<String, TableMeta> byName = new LinkedHashMap<>();
        catalog.tables().forEach(table -> byName.put(table.qualifiedName(), table));
        List<TableMeta> tables = new ArrayList<>();
        for (String name : selected) {
            TableMeta table = byName.get(name);
            if (table == null) {
                continue;
            }
            tables.add(withTrimmedColumns(question, table));
        }

        int bestScore = tableScores.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        String confidence = fallback ? "LOW"
                : (!matchedMetrics.isEmpty() || bestScore >= 100) ? "HIGH" : "MEDIUM";
        List<String> ambiguities = ambiguities(question);
        String reason = reason(matchedMetrics, matchedDimensions, tables, fallback);

        return new LinkResult(question, List.copyOf(tables), List.copyOf(matchedMetrics),
                List.copyOf(matchedDimensions), List.copyOf(joinHints), confidence,
                List.copyOf(ambiguities), reason);
    }

    private TableMeta withTrimmedColumns(String question, TableMeta table) {
        List<ColumnMeta> columns = table.columns().stream()
                .sorted(Comparator.comparingInt(
                        (ColumnMeta column) -> columnScore(question, column)).reversed())
                .limit(MAX_COLUMNS_PER_TABLE)
                .toList();
        return new TableMeta(table.id(), table.schema(), table.table(), table.displayName(),
                table.description(), table.rowScopeColumn(), columns);
    }

    private int nameScore(String question, String name, List<String> synonyms) {
        String text = question.toLowerCase(Locale.ROOT);
        int score = 0;
        if (name != null && name.length() >= 2 && text.contains(name.toLowerCase(Locale.ROOT))) {
            score = 100;
        }
        for (String synonym : synonyms) {
            if (synonym.length() >= 2 && text.contains(synonym.toLowerCase(Locale.ROOT))) {
                score = Math.max(score, 80);
            }
        }
        return score;
    }

    private int textScore(String question, String... values) {
        String text = question.toLowerCase(Locale.ROOT);
        int score = 0;
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String lower = value.toLowerCase(Locale.ROOT);
            if (text.contains(lower)) {
                score = Math.max(score, 100);
            } else {
                score = Math.max(score, bigramHits(text, lower) * 10);
            }
        }
        return Math.min(score, 100);
    }

    private int columnScore(String question, ColumnMeta column) {
        return textScore(question, column.displayName(), column.description(), column.name());
    }

    /**
     * 统计问题与文本的二元词重叠，用于没有分词器的轻量中文匹配。
     */
    private int bigramHits(String question, String value) {
        int hits = 0;
        for (int index = 0; index + 1 < question.length(); index++) {
            String gram = question.substring(index, index + 2);
            if (STOP_GRAMS.contains(gram)) {
                continue;
            }
            if (value.contains(gram)) {
                hits++;
            }
        }
        return hits;
    }

    private List<String> ambiguities(String question) {
        List<String> result = new ArrayList<>();
        if (!CONCRETE_TIME.matcher(question).find()) {
            if (question.contains("最近")) {
                result.add("“最近”缺少具体天数，建议澄清时间范围");
            } else {
                result.add("未识别明确的时间范围（如昨天、本月、2026-09）");
            }
        }
        return result;
    }

    private String reason(List<MetricMeta> metrics, List<DimensionMeta> dimensions,
                          List<TableMeta> tables, boolean fallback) {
        if (fallback) {
            return "没有命中指标/维度/表注释，回退为全部候选表；置信度低，建议澄清";
        }
        List<String> parts = new ArrayList<>();
        if (!metrics.isEmpty()) {
            parts.add("命中指标：" + metrics.stream().map(MetricMeta::name).toList());
        }
        if (!dimensions.isEmpty()) {
            parts.add("命中维度：" + dimensions.stream().map(DimensionMeta::name).toList());
        }
        parts.add("候选表：" + tables.stream().map(TableMeta::qualifiedName).toList());
        return String.join("；", parts);
    }

    private static void addScore(Map<String, Integer> scores, String table, int score) {
        if (table == null || table.isBlank()) {
            return;
        }
        scores.merge(table, score, Math::max);
    }

    private static String tableOf(String columnRef) {
        if (columnRef == null) {
            return "";
        }
        int dot = columnRef.lastIndexOf('.');
        // 没有表限定的维度无法定位到表，交给调用方忽略，不能当成表名。
        return dot < 0 ? "" : columnRef.substring(0, dot);
    }
}
