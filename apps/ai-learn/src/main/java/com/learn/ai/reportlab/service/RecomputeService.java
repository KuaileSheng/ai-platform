package com.learn.ai.reportlab.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

/**
 * 重算任务：消费者反查不到工序键时写入的兜底待办。
 *
 * <p>本实验台实现「按 process_info_id 重建聚合」：先删除该工序的聚合行，再从报工事实
 * 重新汇总写回，最后把任务置为完成。真实生产实现会选择整单/整日重算，逻辑同源。</p>
 */
@Service
public class RecomputeService {

    private static final String REBUILD_PRODUCTION = """
            insert into report_lab.production_output_daily
                (biz_date, production_group_id, production_group_name, section_id, section_name,
                 process_version_id, process_no, process_info_id, produce_order_id, produce_order_code,
                 total, ticket_total, report_count, row_version)
            select reporting_date, production_group_id, production_group_name, section_id, section_name,
                   process_version_id, process_no, process_info_id, produce_order_id, produce_order_code,
                   sum(total), 0, count(*), 0
              from report_lab.reporting_work
             where process_info_id = ?
             group by reporting_date, production_group_id, production_group_name, section_id, section_name,
                      process_version_id, process_no, process_info_id, produce_order_id, produce_order_code
            """;

    private static final String REBUILD_EMPLOYEE = """
            insert into report_lab.employee_output_daily
                (biz_date, production_group_id, production_group_name, employee_id, employ_no, employee_name,
                 produce_order_id, produce_order_code, process_version_id, process_no, process_info_id,
                 process_code, process_name, color_name, size_name, work_price,
                 total, report_count, base_amount, adjust_amount, final_amount, closed_flag, row_version)
            select reporting_date, w.production_group_id, w.production_group_name, w.employee_id,
                   coalesce(e.employee_no, ''), w.employee_name, w.produce_order_id, w.produce_order_code,
                   w.process_version_id, process_no, process_info_id, process_code, process_name,
                   color_name, size_name, work_price,
                   sum(total), count(*), sum(work_price * total), 0, sum(work_price * total), false, 0
              from report_lab.reporting_work w
              left join report_lab.employee e on e.id = w.employee_id
             where process_info_id = ?
             group by reporting_date, w.production_group_id, w.production_group_name, w.employee_id,
                      e.employee_no, w.employee_name, produce_order_id, produce_order_code,
                      process_version_id, process_no, process_info_id, process_code, process_name,
                      color_name, size_name, work_price
            """;

    private final JdbcTemplate jdbcTemplate;

    private final TransactionTemplate transactionTemplate;

    public RecomputeService(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 查询重算任务。
     *
     * @return 任务列表
     */
    public List<Map<String, Object>> listTasks() {
        return jdbcTemplate.queryForList("""
                select id, biz_type, fact_id, process_info_id, status, error_message, create_time
                  from report_lab.recompute_task
                 order by id desc
                 limit 100
                """);
    }

    /**
     * 执行全部可自动修复的任务：任务记录里的 process_info_id 能查到工序时重建聚合。
     *
     * @return 本次完成的任务数
     */
    public int runPending() {
        List<Map<String, Object>> tasks = jdbcTemplate.queryForList("""
                select id, fact_id, process_info_id from report_lab.recompute_task
                 where status = 0 order by id limit 20
                """);
        int done = 0;
        for (Map<String, Object> task : tasks) {
            Long processInfoId = ((Number) task.get("process_info_id")).longValue();
            if (processInfoId <= 0 || lookupProcess(processInfoId) == null) {
                continue;
            }
            fix(((Number) task.get("id")).longValue(), processInfoId);
            done++;
        }
        return done;
    }

    /**
     * 人工指定工序后修复一条任务：回填报工事实的工序键，再重建该工序的聚合。
     *
     * @param taskId        任务 ID
     * @param processInfoId 工序明细 ID
     * @return 实际修复的报工行数
     */
    public int fix(Long taskId, Long processInfoId) {
        Map<String, Object> process = lookupProcess(processInfoId);
        if (process == null) {
            throw new IllegalArgumentException("工序不存在: " + processInfoId);
        }
        return transactionTemplate.execute(status -> {
            Map<String, Object> task = jdbcTemplate.queryForMap(
                    "select id, fact_id from report_lab.recompute_task where id = ?", taskId);
            Long factId = ((Number) task.get("fact_id")).longValue();
            int updated = 0;
            if (factId > 0) {
                updated = jdbcTemplate.update("""
                        update report_lab.reporting_work
                           set process_info_id = ?, process_version_id = ?, process_no = ?,
                               process_code = ?, process_name = ?, update_time = now()
                         where id = ?
                        """, processInfoId,
                        ((Number) process.get("process_id")).longValue(),
                        String.valueOf(process.get("process_no")),
                        String.valueOf(process.get("process_no")),
                        String.valueOf(process.get("process_name")),
                        factId);
            }
            jdbcTemplate.update("delete from report_lab.production_output_daily where process_info_id = ?",
                    processInfoId);
            jdbcTemplate.update(REBUILD_PRODUCTION, processInfoId);
            jdbcTemplate.update("delete from report_lab.employee_output_daily where process_info_id = ?",
                    processInfoId);
            jdbcTemplate.update(REBUILD_EMPLOYEE, processInfoId);
            jdbcTemplate.update("""
                    update report_lab.recompute_task
                       set status = 1, update_time = now()
                     where id = ?
                    """, taskId);
            return updated;
        });
    }

    private Map<String, Object> lookupProcess(Long processInfoId) {
        if (processInfoId == null || processInfoId <= 0) {
            return null;
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select process_id, process_no, process_name from report_lab.process_info where id = ?",
                processInfoId);
        return rows.isEmpty() ? null : rows.get(0);
    }
}
