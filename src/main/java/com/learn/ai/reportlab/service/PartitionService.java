package com.learn.ai.reportlab.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 分区维护：调用 schema.sql 里的 ensure_*_partition 函数创建子分区。
 *
 * <p>函数本身幂等并带 advisory lock，重复调用和多实例并发都安全。</p>
 */
@Service
public class PartitionService {

    private static final Logger log = LoggerFactory.getLogger(PartitionService.class);

    public static final String OUTBOX = "report_lab.fact_change_event";

    public static final List<String> MONTHLY_TABLES = List.of(
            "report_lab.production_output_daily",
            "report_lab.employee_output_daily");

    private final JdbcTemplate jdbcTemplate;

    public PartitionService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 校验表是 PostgreSQL 分区父表（relkind='p'），否则阻断启动。
     *
     * @param table schema.table
     */
    public void assertPartitioned(String table) {
        String[] parts = table.split("\\.");
        List<String> kinds = jdbcTemplate.queryForList("""
                select c.relkind::text
                  from pg_class c
                  join pg_namespace n on n.oid = c.relnamespace
                 where n.nspname = ? and c.relname = ?
                """, String.class, parts[0], parts[1]);
        if (kinds.isEmpty() || !"p".equals(kinds.get(0))) {
            throw new IllegalStateException("报表表 " + table + " 不是 PostgreSQL 分区表，已阻断启动");
        }
    }

    /**
     * 确保某天的 outbox 分区存在。
     *
     * @param day 日期
     */
    public void ensureDay(LocalDate day) {
        jdbcTemplate.queryForList("select report_lab.ensure_day_partition(?, ?)", OUTBOX, day);
        log.info("已确保 outbox 分区：{}", day);
    }

    /**
     * 确保某月的聚合分区存在。
     *
     * @param table schema.table
     * @param month 月份内任意日期
     */
    public void ensureMonth(String table, LocalDate month) {
        jdbcTemplate.queryForList("select report_lab.ensure_month_partition(?, ?)", table, month);
        log.info("已确保聚合分区：{} {}", table, month.withDayOfMonth(1));
    }

    /**
     * 列出当前所有子分区，供页面展示。
     *
     * @return 分区名与父表
     */
    public List<Map<String, Object>> listPartitions() {
        return jdbcTemplate.queryForList("""
                select child.relname as partition_name, parent.relname as parent_name
                  from pg_inherits i
                  join pg_class child on child.oid = i.inhrelid
                  join pg_class parent on parent.oid = i.inhparent
                  join pg_namespace n on n.oid = child.relnamespace
                 where n.nspname = 'report_lab'
                 order by parent.relname, child.relname
                """);
    }
}
