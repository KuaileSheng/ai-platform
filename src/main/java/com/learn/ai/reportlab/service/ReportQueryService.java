package com.learn.ai.reportlab.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 观测接口：事件、积压、聚合、对账、脏标记与水位。
 *
 * <p>全部是只读查询，供实验页面和 curl 演示使用。</p>
 */
@Service
public class ReportQueryService {

    private final JdbcTemplate jdbcTemplate;

    public ReportQueryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 查看 outbox 事件（新到旧）。
     *
     * @param limit 条数
     * @return 事件行
     */
    public List<Map<String, Object>> events(int limit) {
        return jdbcTemplate.queryForList("""
                select id, fact_type, fact_id, event_type, biz_date, schema_version,
                       delta_json::text as delta_json, create_time
                  from report_lab.fact_change_event
                 order by id desc
                 limit ?
                """, Math.max(1, Math.min(limit, 200)));
    }

    /**
     * 消费滞后：未消费事件数、最早/最新事件时间、水位、脏标记数量。
     *
     * @return 滞后指标
     */
    public Map<String, Object> lag() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pendingEvents", jdbcTemplate.queryForObject(
                "select count(*) from report_lab.fact_change_event", Long.class));
        result.put("oldestEvent", jdbcTemplate.queryForObject(
                "select min(create_time) from report_lab.fact_change_event", Object.class));
        result.put("newestEvent", jdbcTemplate.queryForObject(
                "select max(create_time) from report_lab.fact_change_event", Object.class));
        List<Map<String, Object>> watermarks = jdbcTemplate.queryForList(
                "select dataset_code, source_max_create_time, refreshed_at from report_lab.dataset_watermark");
        result.put("watermarks", watermarks);
        result.put("dirtyScopes", jdbcTemplate.queryForList(
                "select dataset_code, scope_key, dirty_version, status, update_time from report_lab.aggregation_dirty order by update_time desc"));
        return result;
    }

    /**
     * 查看某个生产单的两张日聚合。
     *
     * @param orderId 生产单 ID
     * @return 聚合行
     */
    public Map<String, Object> aggregates(Long orderId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("productionOutputDaily", jdbcTemplate.queryForList("""
                select biz_date, production_group_id, section_id, process_version_id, process_no,
                       process_info_id, produce_order_id, total, ticket_total, report_count, row_version
                  from report_lab.production_output_daily
                 where produce_order_id = ?
                 order by biz_date, process_no
                """, orderId));
        result.put("employeeOutputDaily", jdbcTemplate.queryForList("""
                select biz_date, employee_id, employee_name, produce_order_id, process_no,
                       process_info_id, color_name, size_name, work_price,
                       total, report_count, base_amount, final_amount, closed_flag, row_version
                  from report_lab.employee_output_daily
                 where produce_order_id = ?
                 order by biz_date, employee_id, process_no
                """, orderId));
        return result;
    }

    /**
     * 对账：报工事实合计 vs 两张聚合合计。
     *
     * @param orderId 生产单 ID
     * @return 对账结果
     */
    public Map<String, Object> compare(Long orderId) {
        long factTotal = longValue(jdbcTemplate.queryForObject(
                "select coalesce(sum(total), 0) from report_lab.reporting_work where produce_order_id = ?",
                Long.class, orderId));
        long productionTotal = longValue(jdbcTemplate.queryForObject(
                "select coalesce(sum(total), 0) from report_lab.production_output_daily where produce_order_id = ?",
                Long.class, orderId));
        long employeeTotal = longValue(jdbcTemplate.queryForObject(
                "select coalesce(sum(total), 0) from report_lab.employee_output_daily where produce_order_id = ?",
                Long.class, orderId));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("factTotal", factTotal);
        result.put("productionTotal", productionTotal);
        result.put("employeeTotal", employeeTotal);
        result.put("productionDiff", productionTotal - factTotal);
        result.put("employeeDiff", employeeTotal - factTotal);
        result.put("consistent", productionTotal == factTotal && employeeTotal == factTotal);
        return result;
    }

    private static long longValue(Long value) {
        return value == null ? 0L : value;
    }
}
