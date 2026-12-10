package com.query.ai.nlsql;

import com.query.ai.catalog.ColumnMeta;
import com.query.ai.catalog.DimensionMeta;
import com.query.ai.catalog.JoinHintMeta;
import com.query.ai.catalog.MetricMeta;
import com.query.ai.catalog.TableMeta;
import com.query.ai.config.QueryProperties;
import com.query.ai.conversation.PreviousTurn;
import com.query.ai.linking.LinkResult;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * 把 Schema Linking 结果组装成模型 Prompt。
 *
 * <p>规则文本放在 resources/prompts 下，Java 只负责上下文拼装；
 * 这样 Prompt 可以独立评审、版本化，而不是散落在业务代码里。</p>
 */
@Component
public class PromptBuilder {

    private final String systemTemplate;

    private final String repairInstruction;

    private final QueryProperties properties;

    public PromptBuilder(ResourceLoader resourceLoader, QueryProperties properties) {
        this.systemTemplate = read(resourceLoader.getResource("classpath:prompts/nl2sql-system.md"));
        this.repairInstruction = read(resourceLoader.getResource("classpath:prompts/nl2sql-repair.md"));
        this.properties = properties;
    }

    public String systemPrompt() {
        return systemTemplate
                .replace("{{referenceDate}}", properties.getQuery().getReferenceDate())
                .replace("{{timezone}}", properties.getQuery().getTimezone());
    }

    public String firstUserPrompt(LinkResult link) {
        return firstUserPrompt(link, null);
    }

    public String firstUserPrompt(LinkResult link, PreviousTurn previous) {
        return context(link, previous) + "\n请返回 JSON。";
    }

    public String repairUserPrompt(LinkResult link, String failedSql,
                                   String errorCode, String errorMessage) {
        return repairUserPrompt(link, null, failedSql, errorCode, errorMessage);
    }

    public String repairUserPrompt(LinkResult link, PreviousTurn previous, String failedSql,
                                   String errorCode, String errorMessage) {
        return repairInstruction + "\n\n"
                + context(link, previous) + "\n"
                + "失败 SQL：\n" + failedSql + "\n"
                + "错误码：" + errorCode + "\n"
                + "错误信息：" + errorMessage + "\n"
                + "请返回修正后的 JSON。";
    }

    private String context(LinkResult link) {
        return context(link, null);
    }

    private String context(LinkResult link, PreviousTurn previous) {
        StringBuilder builder = new StringBuilder();
        builder.append("用户问题：").append(link.question()).append("\n\n");
        builder.append("【可用表】\n");
        for (TableMeta table : link.tables()) {
            builder.append("- ").append(table.qualifiedName());
            if (table.description() != null && !table.description().isBlank()) {
                builder.append("（").append(table.description()).append("）");
            }
            builder.append('\n');
            for (ColumnMeta column : table.columns()) {
                builder.append("  列：").append(column.name());
                if (column.dataType() != null) {
                    builder.append(' ').append(column.dataType());
                }
                if (column.description() != null && !column.description().isBlank()) {
                    builder.append(" — ").append(column.description());
                }
                builder.append('\n');
            }
        }

        builder.append("\n【可用指标】\n");
        for (MetricMeta metric : link.metrics()) {
            builder.append("- ").append(metric.code()).append("（").append(metric.name()).append("）：")
                    .append(metric.expression());
            if (metric.baseTable() != null) {
                builder.append("；主表=").append(metric.baseTable());
            }
            if (metric.description() != null && !metric.description().isBlank()) {
                builder.append("；").append(metric.description());
            }
            builder.append('\n');
        }

        builder.append("\n【可用维度】\n");
        for (DimensionMeta dimension : link.dimensions()) {
            builder.append("- ").append(dimension.name()).append(" → ")
                    .append(dimension.columnRef()).append('\n');
        }

        builder.append("\n【可用 JOIN】\n");
        for (JoinHintMeta hint : link.joinHints()) {
            builder.append("- ").append(hint.leftTable()).append(" = ")
                    .append(hint.rightTable()).append("：")
                    .append(hint.joinCondition()).append("（").append(hint.cardinality()).append("）\n");
        }

        if (!link.ambiguityReasons().isEmpty()) {
            builder.append("\n【歧义提示】\n");
            link.ambiguityReasons().forEach(item -> builder.append("- ").append(item).append('\n'));
        }

        if (previous != null) {
            builder.append("\n【上一轮上下文】\n");
            builder.append("上一轮问题：").append(previous.question()).append('\n');
            if ("CLARIFICATION".equals(previous.status())) {
                builder.append("上一轮系统请求了澄清，用户本轮是在补充信息；")
                        .append("请结合上一轮问题理解本轮回答，不要把它当成一个全新的问题。\n");
            } else if (previous.sql() != null && !previous.sql().isBlank()) {
                builder.append("上一轮 SQL：\n").append(previous.sql()).append('\n');
                builder.append("如果本轮是“把某厂也加上”“按某维度拆开”“只看某范围”等追问，")
                        .append("请在上一轮 SQL 基础上修改，不要重新猜测业务意图。\n");
            }
        }
        return builder.toString();
    }

    private String read(Resource resource) {
        try {
            return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("读取 Prompt 资源失败：" + resource.getDescription(), exception);
        }
    }
}
