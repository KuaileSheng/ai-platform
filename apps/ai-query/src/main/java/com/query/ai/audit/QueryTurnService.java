package com.query.ai.audit;

import com.query.ai.conversation.PreviousTurn;
import com.query.ai.error.QueryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * 记录取数会话、轮次与阶段审计。
 *
 * <p>会话在第一次提问时创建，后续轮次复用同一个 sessionId；多轮上下文只读取
 * 最近几轮的问题、SQL、状态和涉及的表，不把结果行塞回模型。</p>
 *
 * <p>审计失败不阻断查询结果：用独立事务包裹轮次和审计写入，失败时整体回滚并返回 -1。</p>
 */
@Service
public class QueryTurnService {

    private static final Logger log = LoggerFactory.getLogger(QueryTurnService.class);

    private final JdbcTemplate metadataJdbc;

    private final ObjectMapper objectMapper;

    private final TransactionTemplate transactionTemplate;

    public QueryTurnService(JdbcTemplate metadataJdbc, ObjectMapper objectMapper,
                            PlatformTransactionManager transactionManager) {
        this.metadataJdbc = metadataJdbc;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * 新建会话；sessionId 为空时由取数服务调用。
     */
    public long createSession(String username, String datasourceCode, String question) {
        Long datasourceId = datasourceId(datasourceCode);
        String title = truncate(question == null || question.isBlank() ? "取数会话" : question.trim());
        Long sessionId = metadataJdbc.queryForObject("""
                        insert into aq_query_session (username, datasource_id, title)
                        values (?, ?, ?)
                        returning id
                        """, Long.class, username, datasourceId, title);
        return sessionId == null ? -1 : sessionId;
    }

    /**
     * 校验会话归属和数据源；sessionId 为空时新建。
     */
    public long ensureSession(String username, String datasourceCode, String question, Long sessionId) {
        if (sessionId == null) {
            return createSession(username, datasourceCode, question);
        }
        requireSession(username, datasourceCode, sessionId);
        return sessionId;
    }

    /**
     * 读取最近 3 轮上下文，按时间倒序。
     */
    public List<PreviousTurn> recentTurns(String username, String datasourceCode, long sessionId) {
        requireSession(username, datasourceCode, sessionId);
        List<Map<String, Object>> rows = metadataJdbc.queryForList("""
                select question, plan_json, sql_text, status, row_count
                  from aq_query_turn
                 where session_id = ?
                 order by seq desc
                 limit 3
                """, sessionId);
        List<PreviousTurn> turns = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            turns.add(new PreviousTurn(
                    nullable(row.get("question")),
                    nullable(row.get("sql_text")),
                    nullable(row.get("status")),
                    row.get("row_count") == null ? 0 : ((Number) row.get("row_count")).intValue(),
                    planTables(nullable(row.get("plan_json")))));
        }
        return List.copyOf(turns);
    }

    /**
     * 记录一轮取数。
     *
     * @return turnId；审计写入失败时返回 -1
     */
    public long record(String username, long sessionId, String datasourceCode, String question,
                       String sql, List<String> tables, String scope, int rowCount,
                       boolean truncated, long durationMs, String status,
                       String errorCode, String errorStage) {
        try {
            Long turnId = transactionTemplate.execute(txStatus -> doRecord(username, sessionId,
                    datasourceCode, question, sql, tables, scope, rowCount, truncated, durationMs,
                    status, errorCode, errorStage));
            return turnId == null ? -1 : turnId;
        } catch (RuntimeException exception) {
            log.warn("取数审计写入失败 username={} datasource={} sessionId={}",
                    username, datasourceCode, sessionId, exception);
            return -1;
        }
    }

    private long doRecord(String username, long sessionId, String datasourceCode, String question,
                          String sql, List<String> tables, String scope, int rowCount,
                          boolean truncated, long durationMs, String status,
                          String errorCode, String errorStage) {
        Long datasourceId = datasourceId(datasourceCode);
        Integer seq = metadataJdbc.queryForObject("""
                select coalesce(max(seq), 0) + 1 from aq_query_turn where session_id = ?
                """, Integer.class, sessionId);
        String storedQuestion = question == null || question.isBlank()
                ? "手写 SQL 调试" : question.trim();
        String planJson = objectMapper.writeValueAsString(Map.of(
                "tables", tables == null ? List.of() : tables));
        Long turnId = metadataJdbc.queryForObject("""
                        insert into aq_query_turn
                            (session_id, seq, question, plan_json, sql_text, sql_hash, status,
                             row_count, truncated, duration_ms, error_code, error_stage)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        returning id
                        """, Long.class,
                sessionId, seq, storedQuestion, planJson, sql, sqlHash(sql), status,
                rowCount, truncated, durationMs, errorCode, errorStage);
        metadataJdbc.update("""
                        insert into aq_query_audit_event
                            (turn_id, username, datasource_id, phase, decision, detail_json)
                        values (?, ?, ?, ?, ?, ?)
                        """,
                turnId, username, datasourceId,
                errorStage == null ? "execute" : errorStage,
                "FAILED".equals(status) ? "DENY" : "ALLOW",
                objectMapper.writeValueAsString(Map.of(
                        "sql", sql == null ? "" : sql,
                        "tables", tables == null ? List.of() : tables,
                        "scope", scope == null ? "" : scope,
                        "rowCount", rowCount,
                        "truncated", truncated,
                        "durationMs", durationMs,
                        "errorCode", errorCode == null ? "" : errorCode)));
        metadataJdbc.update("update aq_query_session set updated_at = now() where id = ?", sessionId);
        return turnId == null ? -1 : turnId;
    }

    private void requireSession(String username, String datasourceCode, long sessionId) {
        List<Map<String, Object>> rows = metadataJdbc.queryForList("""
                select s.username, d.code
                  from aq_query_session s
                  join aq_datasource d on d.id = s.datasource_id
                 where s.id = ?
                """, sessionId);
        if (rows.isEmpty()
                || !username.equals(String.valueOf(rows.getFirst().get("username")))
                || !datasourceCode.equals(String.valueOf(rows.getFirst().get("code")))) {
            throw new QueryException("SESSION_NOT_FOUND", "input",
                    "会话不存在或不属于当前用户");
        }
    }

    private List<String> planTables(String planJson) {
        if (planJson == null || planJson.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(planJson);
            JsonNode tables = root.get("tables");
            if (tables == null || !tables.isArray()) {
                return List.of();
            }
            List<String> result = new ArrayList<>();
            tables.forEach(node -> {
                if (node.isTextual()) {
                    result.add(node.asText());
                }
            });
            return List.copyOf(result);
        } catch (RuntimeException exception) {
            return List.of();
        }
    }

    private Long datasourceId(String datasourceCode) {
        try {
            return metadataJdbc.queryForObject(
                    "select id from aq_datasource where code = ?", Long.class, datasourceCode);
        } catch (RuntimeException exception) {
            throw new QueryException("DATASOURCE_NOT_FOUND", "input",
                    "数据源不存在或未配置：" + datasourceCode);
        }
    }

    private String truncate(String text) {
        return text.length() > 100 ? text.substring(0, 100) : text;
    }

    private String nullable(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String sqlHash(String sql) {
        if (sql == null) {
            return null;
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(sql.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            return null;
        }
    }
}
