package com.learn.ai.reportlab.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 历史回填：把报工事实按维度重新汇总进日底稿。
 *
 * <p>采用「区间内先删后插」的覆盖式回填，幂等且不会和事件累加重复。
 * 注意回填期间应暂停消费者或选择不重叠的日期区间，避免覆盖新事件累加结果。</p>
 */
@Service
public class BackfillService {

    private static final String INSERT_PRODUCTION = """
            insert into report_lab.production_output_daily
                (biz_date, production_group_id, production_group_name, section_id, section_name,
                 process_version_id, process_no, process_info_id, produce_order_id, produce_order_code,
                 total, ticket_total, report_count, row_version)
            select reporting_date, production_group_id, production_group_name, section_id, section_name,
                   process_version_id, process_no, process_info_id, produce_order_id, produce_order_code,
                   sum(total), 0, count(*), 0
              from report_lab.reporting_work
             where reporting_date between ? and ?
             group by reporting_date, production_group_id, production_group_name, section_id, section_name,
                      process_version_id, process_no, process_info_id, produce_order_id, produce_order_code
            """;

    private static final String INSERT_EMPLOYEE = """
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
             where reporting_date between ? and ?
             group by reporting_date, w.production_group_id, w.production_group_name, w.employee_id,
                      e.employee_no, w.employee_name, produce_order_id, produce_order_code,
                      process_version_id, process_no, process_info_id, process_code, process_name,
                      color_name, size_name, work_price
            """;

    private final JdbcTemplate jdbcTemplate;

    private final TransactionTemplate transactionTemplate;

    public BackfillService(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 覆盖式回填指定日期区间。
     *
     * @param from 开始日期（含）
     * @param to   结束日期（含）
     * @return 删除/写入的行数统计
     */
    public Map<String, Object> backfill(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("日期区间不合法");
        }
        return transactionTemplate.execute(status -> {
            int deletedProduction = jdbcTemplate.update(
                    "delete from report_lab.production_output_daily where biz_date between ? and ?", from, to);
            int insertedProduction = jdbcTemplate.update(INSERT_PRODUCTION, from, to);
            int deletedEmployee = jdbcTemplate.update(
                    "delete from report_lab.employee_output_daily where biz_date between ? and ?", from, to);
            int insertedEmployee = jdbcTemplate.update(INSERT_EMPLOYEE, from, to);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("from", from.toString());
            result.put("to", to.toString());
            result.put("productionDeleted", deletedProduction);
            result.put("productionInserted", insertedProduction);
            result.put("employeeDeleted", deletedEmployee);
            result.put("employeeInserted", insertedEmployee);
            return result;
        });
    }
}
