package com.learn.ai.reportlab.service;

import com.learn.ai.reportlab.model.ReportDelta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表增量消费 worker（可多实例）。
 *
 * <p>每次 {@link #consumeOnce} 是一个独立事务：抢一批事件 → 累加聚合 → 删除事件 → 推水位。
 * worker 本身不持有状态，可以被多个线程/多个实例同时使用；并发安全依赖
 * {@code for update skip locked} 与「累加 + 删除同事务」。</p>
 */
public class ReportDeltaWorker {

    private static final Logger log = LoggerFactory.getLogger(ReportDeltaWorker.class);

    private static final String LOCK_SQL_SKIP_LOCKED = """
            select id, fact_type, fact_id, event_type, biz_date, schema_version,
                   delta_json::text as delta_json, create_time
              from report_lab.fact_change_event
             where create_time >= now() - make_interval(days => ?)
             order by id
             limit ?
             for update skip locked
            """;

    private static final String LOCK_SQL_WAIT = """
            select id, fact_type, fact_id, event_type, biz_date, schema_version,
                   delta_json::text as delta_json, create_time
              from report_lab.fact_change_event
             where create_time >= now() - make_interval(days => ?)
             order by id
             limit ?
             for update
            """;

    private static final String DELETE_EVENT_SQL = """
            delete from report_lab.fact_change_event where id = ? and create_time = ?
            """;

    private static final String RESOLVE_PROCESS_SQL = """
            select process_id, process_no from report_lab.process_info where id = ?
            """;

    private static final String UPSERT_PRODUCTION = """
            insert into report_lab.production_output_daily
                (biz_date, production_group_id, production_group_name, section_id, section_name,
                 process_version_id, process_no, process_info_id, produce_order_id, produce_order_code,
                 total, ticket_total, report_count, row_version)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
            on conflict (biz_date, production_group_id, section_id, process_version_id, process_no, produce_order_id)
            do update set
                total = report_lab.production_output_daily.total + excluded.total,
                ticket_total = report_lab.production_output_daily.ticket_total + excluded.ticket_total,
                report_count = report_lab.production_output_daily.report_count + excluded.report_count,
                production_group_name = coalesce(nullif(excluded.production_group_name, ''),
                                                 report_lab.production_output_daily.production_group_name),
                section_name = coalesce(nullif(excluded.section_name, ''),
                                        report_lab.production_output_daily.section_name),
                produce_order_code = coalesce(nullif(excluded.produce_order_code, ''),
                                              report_lab.production_output_daily.produce_order_code),
                process_info_id = case when excluded.process_info_id > 0
                                       then excluded.process_info_id
                                       else report_lab.production_output_daily.process_info_id end,
                row_version = report_lab.production_output_daily.row_version + 1,
                update_time = now()
            """;

    private static final String DELETE_EMPTY_PRODUCTION = """
            delete from report_lab.production_output_daily
             where biz_date = ? and production_group_id = ? and section_id = ?
               and process_version_id = ? and process_no = ? and produce_order_id = ?
               and total = 0 and ticket_total = 0 and report_count = 0
            """;

    private static final String UPSERT_EMPLOYEE = """
            insert into report_lab.employee_output_daily
                (biz_date, production_group_id, production_group_name, employee_id, employ_no, employee_name,
                 produce_order_id, produce_order_code, process_version_id, process_no, process_info_id,
                 process_code, process_name, color_name, size_name, work_price,
                 total, report_count, base_amount, adjust_amount, final_amount, closed_flag, row_version)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, 0)
            on conflict (biz_date, production_group_id, employee_id, produce_order_id,
                         process_version_id, process_no, color_name, size_name, work_price)
            do update set
                total = report_lab.employee_output_daily.total + excluded.total,
                report_count = report_lab.employee_output_daily.report_count + excluded.report_count,
                base_amount = report_lab.employee_output_daily.base_amount + excluded.base_amount,
                adjust_amount = report_lab.employee_output_daily.adjust_amount + excluded.adjust_amount,
                final_amount = report_lab.employee_output_daily.final_amount + excluded.final_amount,
                production_group_name = coalesce(nullif(excluded.production_group_name, ''),
                                                 report_lab.employee_output_daily.production_group_name),
                employ_no = coalesce(nullif(excluded.employ_no, ''),
                                     report_lab.employee_output_daily.employ_no),
                employee_name = coalesce(nullif(excluded.employee_name, ''),
                                         report_lab.employee_output_daily.employee_name),
                produce_order_code = coalesce(nullif(excluded.produce_order_code, ''),
                                              report_lab.employee_output_daily.produce_order_code),
                process_info_id = case when excluded.process_info_id > 0
                                       then excluded.process_info_id
                                       else report_lab.employee_output_daily.process_info_id end,
                process_code = coalesce(nullif(excluded.process_code, ''),
                                        report_lab.employee_output_daily.process_code),
                process_name = coalesce(nullif(excluded.process_name, ''),
                                        report_lab.employee_output_daily.process_name),
                row_version = report_lab.employee_output_daily.row_version + 1,
                update_time = now()
            where report_lab.employee_output_daily.closed_flag = false
            """;

    private static final String DELETE_EMPTY_EMPLOYEE = """
            delete from report_lab.employee_output_daily
             where biz_date = ? and production_group_id = ? and employee_id = ?
               and produce_order_id = ? and process_version_id = ? and process_no = ?
               and color_name = ? and size_name = ? and work_price = ?
               and total = 0 and report_count = 0 and base_amount = 0
            """;

    private static final String UPSERT_DIRTY = """
            insert into report_lab.aggregation_dirty (dataset_code, scope_key, dirty_version, status, update_time)
            values (?, ?, 1, 0, now())
            on conflict (dataset_code, scope_key)
            do update set dirty_version = report_lab.aggregation_dirty.dirty_version + 1,
                          update_time = now()
            """;

    private static final String UPSERT_WATERMARK = """
            insert into report_lab.dataset_watermark (dataset_code, source_max_create_time, refreshed_at)
            values (?, ?, now())
            on conflict (dataset_code)
            do update set source_max_create_time = greatest(
                              coalesce(report_lab.dataset_watermark.source_max_create_time,
                                       excluded.source_max_create_time),
                              excluded.source_max_create_time),
                          refreshed_at = now()
            """;

    private static final String INSERT_RECOMPUTE = """
            insert into report_lab.recompute_task (biz_type, fact_id, process_info_id, status, error_message)
            values (?, ?, ?, 0, ?)
            """;

    private final JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper;

    private final TransactionTemplate transactionTemplate;

    private final int windowDays;

    public ReportDeltaWorker(JdbcTemplate jdbcTemplate,
                             ObjectMapper objectMapper,
                             TransactionTemplate transactionTemplate,
                             int windowDays) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
        this.windowDays = windowDays;
    }

    /**
     * 消费一批事件。
     *
     * <p>多个 worker 并发更新相同的聚合行时可能出现死锁；整批事务回滚后重试是安全的，
     * 因为事件只有在累加成功之后才删除。这里演示带退避的有限重试。</p>
     *
     * @param batchSize   本批上限
     * @param skipLocked  true 使用 for update skip locked；false 退化为 for update（会阻塞）
     * @param slowMs      每条事件处理后的模拟耗时，用于拉大并发窗口
     * @return 本批处理结果（事件 ID + 重试次数）
     */
    public ConsumptionResult consumeOnce(int batchSize, boolean skipLocked, long slowMs) {
        int retries = 0;
        while (true) {
            try {
                List<Long> processed = transactionTemplate.execute(
                        status -> doConsume(batchSize, skipLocked, slowMs));
                return new ConsumptionResult(processed == null ? List.of() : processed, retries);
            } catch (ConcurrencyFailureException exception) {
                if (retries >= 3) {
                    throw exception;
                }
                retries++;
                log.warn("消费批次发生并发冲突，整批回滚后重试，retry={}", retries);
                sleepQuietly(20L * retries);
            }
        }
    }

    /** 一批消费结果。 */
    public record ConsumptionResult(List<Long> ids, int retries) {
    }

    private List<Long> doConsume(int batchSize, boolean skipLocked, long slowMs) {
        String sql = skipLocked ? LOCK_SQL_SKIP_LOCKED : LOCK_SQL_WAIT;
        List<Map<String, Object>> events = jdbcTemplate.queryForList(sql, windowDays, batchSize);
        if (events.isEmpty()) {
            return List.of();
        }
        List<Long> processed = new ArrayList<>(events.size());
        for (Map<String, Object> event : events) {
            applyEvent(event);
            processed.add(((Number) event.get("id")).longValue());
            sleepQuietly(slowMs);
        }
        for (Map<String, Object> event : events) {
            jdbcTemplate.update(DELETE_EVENT_SQL, event.get("id"), event.get("create_time"));
        }
        updateWatermarks(events);
        return processed;
    }

    private void applyEvent(Map<String, Object> event) {
        if (!"REPORTING_WORK".equals(stringValue(event.get("fact_type")))) {
            return;
        }
        ReportDelta delta = readDelta(stringValue(event.get("delta_json")));
        if (delta == null || delta.getDim() == null || delta.getMeasure() == null) {
            return;
        }
        LocalDate bizDate = toLocalDate(event.get("biz_date"));
        ReportDelta.Dim dim = delta.getDim();
        if (!resolveProcessKey(event, dim)) {
            return;
        }
        normalize(dim, bizDate);
        applyAggregates(bizDate, dim, delta.getMeasure());
        mergeProgressDirty(dim);
    }

    private boolean resolveProcessKey(Map<String, Object> event, ReportDelta.Dim dim) {
        boolean missing = dim.getProcessVersionId() == null || dim.getProcessVersionId() <= 0
                || dim.getProcessNo() == null || dim.getProcessNo().isBlank();
        if (!missing) {
            return true;
        }
        Long processInfoId = dim.getProcessInfoId();
        if (processInfoId != null && processInfoId > 0) {
            List<Map<String, Object>> resolved =
                    jdbcTemplate.queryForList(RESOLVE_PROCESS_SQL, processInfoId);
            if (!resolved.isEmpty()) {
                Map<String, Object> row = resolved.get(0);
                dim.setProcessVersionId(asLong(row.get("process_id")));
                dim.setProcessNo(stringValue(row.get("process_no")));
                return true;
            }
        }
        jdbcTemplate.update(INSERT_RECOMPUTE, "PROCESS_REKEY", asLong(event.get("fact_id")),
                processInfoId == null ? 0L : processInfoId,
                "工序明细反查失败，eventId=" + event.get("id"));
        return false;
    }

    private void normalize(ReportDelta.Dim dim, LocalDate bizDate) {
        dim.setGroupId(nzLong(dim.getGroupId()));
        dim.setSectionId(nzLong(dim.getSectionId()));
        dim.setProcessVersionId(nzLong(dim.getProcessVersionId()));
        dim.setProcessInfoId(nzLong(dim.getProcessInfoId()));
        dim.setOrderId(nzLong(dim.getOrderId()));
        dim.setEmployeeId(nzLong(dim.getEmployeeId()));
        dim.setProcessNo(dim.getProcessNo() == null ? "" : dim.getProcessNo());
        dim.setColorName(dim.getColorName() == null ? "" : dim.getColorName());
        dim.setSizeName(dim.getSizeName() == null ? "" : dim.getSizeName());
        dim.setWorkDayFlag(dim.getWorkDayFlag() == null ? Boolean.TRUE : dim.getWorkDayFlag());
        if (dim.getDayOfWeek() == null && bizDate != null) {
            dim.setDayOfWeek(bizDate.getDayOfWeek().getValue());
        }
    }

    private void applyAggregates(LocalDate bizDate, ReportDelta.Dim dim, ReportDelta.Measure measure) {
        if (ReportDeltaFactory.isAllZero(measure)) {
            return;
        }
        int total = measure.getTotal();
        int count = measure.getCount();
        BigDecimal workPrice = dim.getWorkPrice() == null ? BigDecimal.ZERO : dim.getWorkPrice();
        BigDecimal baseAmount = workPrice.multiply(BigDecimal.valueOf(total));

        jdbcTemplate.update(UPSERT_PRODUCTION,
                bizDate, dim.getGroupId(), dim.getGroupName(), dim.getSectionId(), dim.getSectionName(),
                dim.getProcessVersionId(), dim.getProcessNo(), dim.getProcessInfoId(),
                dim.getOrderId(), dim.getOrderCode(),
                total, measure.getTicketTotal(), count);
        jdbcTemplate.update(DELETE_EMPTY_PRODUCTION,
                bizDate, dim.getGroupId(), dim.getSectionId(), dim.getProcessVersionId(),
                dim.getProcessNo(), dim.getOrderId());

        jdbcTemplate.update(UPSERT_EMPLOYEE,
                bizDate, dim.getGroupId(), dim.getGroupName(), dim.getEmployeeId(),
                dim.getEmployNo(), dim.getEmployeeName(), dim.getOrderId(), dim.getOrderCode(),
                dim.getProcessVersionId(), dim.getProcessNo(), dim.getProcessInfoId(),
                dim.getProcessCode(), dim.getProcessName(), dim.getColorName(), dim.getSizeName(),
                workPrice, total, count, baseAmount, BigDecimal.ZERO, baseAmount);
        jdbcTemplate.update(DELETE_EMPTY_EMPLOYEE,
                bizDate, dim.getGroupId(), dim.getEmployeeId(), dim.getOrderId(),
                dim.getProcessVersionId(), dim.getProcessNo(), dim.getColorName(), dim.getSizeName(),
                workPrice);
    }

    private void mergeProgressDirty(ReportDelta.Dim dim) {
        if (dim.getOrderId() == null || dim.getOrderId() <= 0) {
            return;
        }
        // 同一个生产单的脏标记用事务级 advisory lock 串行化，避免 ON CONFLICT 并发插入死锁。
        jdbcTemplate.queryForList("select pg_advisory_xact_lock(hashtext(?))",
                "PRODUCTION_PROGRESS:" + dim.getOrderId());
        jdbcTemplate.update(UPSERT_DIRTY, "PRODUCTION_PROGRESS", String.valueOf(dim.getOrderId()));
        jdbcTemplate.update(UPSERT_DIRTY, "PRODUCTION_PROGRESS_DETAIL", String.valueOf(dim.getOrderId()));
    }

    private void updateWatermarks(List<Map<String, Object>> events) {
        Map<String, Instant> maxByDataset = new LinkedHashMap<>();
        for (Map<String, Object> event : events) {
            Instant createTime = toInstant(event.get("create_time"));
            maxByDataset.merge("REPORTING_WORK", createTime,
                    (left, right) -> left.isAfter(right) ? left : right);
        }
        for (Map.Entry<String, Instant> entry : maxByDataset.entrySet()) {
            jdbcTemplate.update(UPSERT_WATERMARK, entry.getKey(), Timestamp.from(entry.getValue()));
        }
    }

    private ReportDelta readDelta(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, ReportDelta.class);
        } catch (Exception exception) {
            log.warn("delta_json 解析失败，跳过事件：{}", json, exception);
            return null;
        }
    }

    private static void sleepQuietly(long slowMs) {
        if (slowMs <= 0) {
            return;
        }
        try {
            Thread.sleep(slowMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static long nzLong(Long value) {
        return value == null ? 0L : value;
    }

    private static Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(String.valueOf(value));
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        return Instant.parse(String.valueOf(value));
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof Date date) {
            return date.toLocalDate();
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        return LocalDate.parse(String.valueOf(value));
    }
}
