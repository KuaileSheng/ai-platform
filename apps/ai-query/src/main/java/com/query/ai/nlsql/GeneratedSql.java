package com.query.ai.nlsql;

import java.util.List;
import java.util.Map;

/**
 * 模型返回的结构化取数计划。
 *
 * @param needClarification    是否需要先澄清
 * @param clarificationQuestion 澄清问题
 * @param sql                  生成的 SQL
 * @param explanation          一句话说明
 * @param assumptions          口径/时间假设
 * @param chart                图表建议，可为空
 */
public record GeneratedSql(boolean needClarification, String clarificationQuestion, String sql,
                           String explanation, List<String> assumptions,
                           Map<String, Object> chart) {
}
