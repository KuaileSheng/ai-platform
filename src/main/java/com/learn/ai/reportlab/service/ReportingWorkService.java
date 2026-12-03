package com.learn.ai.reportlab.service;

import tools.jackson.databind.ObjectMapper;
import com.learn.ai.reportlab.model.ReportDelta;
import com.learn.ai.reportlab.model.ReportingCommand;
import com.learn.ai.reportlab.model.ReportingRow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 报工事实写入 + outbox 事件生产。
 *
 * <p>所有写操作都在同一个事务里完成「写事实 + 写事件」，报工回滚时事件一并回滚。
 * 修改拆成旧值负数、新值正数两条事件；删除写一条负数事件后物理删除事实。</p>
 */
@Service
public class ReportingWorkService {

    private static final String SELECT_ROW = """
            select w.id, w.employee_id, e.employee_no, w.employee_name,
                   w.production_group_id, w.production_group_name,
                   w.section_id, w.section_name,
                   w.produce_order_id, w.produce_order_code,
                   w.process_version_id, w.process_no, w.process_info_id,
                   w.process_code, w.process_name,
                   w.color_name, w.size_name, w.work_price, w.total, w.reporting_date
            from report_lab.reporting_work w
            left join report_lab.employee e on e.id = w.employee_id
            where w.id = ?
            """;

    private static final String INSERT_ROW = """
            insert into report_lab.reporting_work
                (employee_id, employee_name, production_group_id, production_group_name,
                 section_id, section_name, produce_order_id, produce_order_code,
                 process_version_id, process_no, process_info_id, process_code, process_name,
                 color_name, size_name, work_price, total, reporting_date)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            returning id
            """;

    private static final String INSERT_EVENT = """
            insert into report_lab.fact_change_event
                (fact_type, fact_id, event_type, biz_date, schema_version, delta_json)
            values ('REPORTING_WORK', ?, ?, ?, 2, ?::jsonb)
            """;

    private final JdbcTemplate jdbcTemplate;

    private final TransactionTemplate transactionTemplate;

    private final ObjectMapper objectMapper;

    public ReportingWorkService(JdbcTemplate jdbcTemplate,
                                TransactionTemplate transactionTemplate,
                                ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 新增报工：写事实 + 写一条正增量事件。
     *
     * @param command 入参
     * @return 落库后的报工行
     */
    public ReportingRow add(ReportingCommand command) {
        validate(command);
        Map<String, Object> process = lookupProcess(command.processInfoId());
        String processNo = command.processNo() != null && !command.processNo().isBlank()
                ? command.processNo()
                : stringValue(process.get("process_no"));
        String processName = stringValue(process.get("process_name"));
        BigDecimal workPrice = command.workPrice() == null ? BigDecimal.ZERO : command.workPrice();
        return transactionTemplate.execute(status -> {
            Long id = jdbcTemplate.queryForObject(INSERT_ROW, Long.class,
                    command.employeeId(),
                    employeeName(command.employeeId()),
                    nz(command.groupId(), 0L),
                    nz(command.groupName(), ""),
                    nz(command.sectionId(), 0L),
                    nz(command.sectionName(), ""),
                    command.orderId(),
                    nz(command.orderCode(), ""),
                    nz(command.processVersionId(), 0L),
                    nz(processNo, ""),
                    nz(command.processInfoId(), 0L),
                    nz(processNo, ""),
                    nz(processName, ""),
                    nz(command.colorName(), ""),
                    nz(command.sizeName(), ""),
                    workPrice,
                    command.total(),
                    command.reportingDate());
            ReportingRow row = requireRow(id);
            appendEvent(row, "INSERT", 1);
            return row;
        });
    }

    /**
     * 修改报工数量（可选改报工日期）：写旧值负增量 + 新值正增量。
     *
     * @param id      报工 ID
     * @param newTotal 新数量
     * @param newDate  新报工日期，为空表示不改
     * @return 修改后的报工行
     */
    public ReportingRow modifyTotal(Long id, Integer newTotal, LocalDate newDate) {
        if (newTotal == null || newTotal <= 0) {
            throw new IllegalArgumentException("total 必须大于 0");
        }
        return transactionTemplate.execute(status -> {
            ReportingRow before = requireRow(id);
            jdbcTemplate.update("""
                    update report_lab.reporting_work
                       set total = ?, reporting_date = coalesce(?, reporting_date), update_time = now()
                     where id = ?
                    """, newTotal, newDate, id);
            ReportingRow after = requireRow(id);
            appendEvent(before, "UPDATE", -1);
            appendEvent(after, "UPDATE", 1);
            return after;
        });
    }

    /**
     * 删除报工：先写负数事件，再物理删除事实。
     *
     * @param id 报工 ID
     */
    public void delete(Long id) {
        transactionTemplate.executeWithoutResult(status -> {
            ReportingRow before = requireRow(id);
            appendEvent(before, "DELETE", -1);
            jdbcTemplate.update("delete from report_lab.reporting_work where id = ?", id);
        });
    }

    /**
     * 批量造报工与事件，用于并发消费实验。
     *
     * <p>一个事务里循环写入事实与 INSERT 事件；员工、工序、色码轮换，便于观察多个
     * worker 各自抢到不同事件。</p>
     *
     * @param count     条数（1~500）
     * @param orderId   生产单 ID
     * @param orderCode 生产单号
     * @return 实际写入的报工数
     */
    public int addBatch(int count, Long orderId, String orderCode) {
        int rows = Math.max(1, Math.min(count, 500));
        List<Map<String, Object>> employees = jdbcTemplate.queryForList(
                "select id, employee_no, employee_name from report_lab.employee order by id");
        List<Map<String, Object>> processes = jdbcTemplate.queryForList(
                "select id, process_id, process_no, process_name from report_lab.process_info order by id");
        if (employees.isEmpty() || processes.isEmpty()) {
            throw new IllegalStateException("缺少员工或工序种子数据");
        }
        String[] colors = {"橙色", "蓝色", "白色"};
        String[] sizes = {"S", "M", "L"};
        LocalDate date = LocalDate.now();
        return transactionTemplate.execute(status -> {
            for (int i = 0; i < rows; i++) {
                Map<String, Object> employee = employees.get(i % employees.size());
                Map<String, Object> process = processes.get(i % processes.size());
                Long employeeId = ((Number) employee.get("id")).longValue();
                String employeeName = String.valueOf(employee.get("employee_name"));
                String employNo = String.valueOf(employee.get("employee_no"));
                Long processInfoId = ((Number) process.get("id")).longValue();
                Long processVersionId = ((Number) process.get("process_id")).longValue();
                String processNo = String.valueOf(process.get("process_no"));
                String processName = String.valueOf(process.get("process_name"));
                int total = 1 + (i % 5);
                BigDecimal price = BigDecimal.valueOf(1.0 + (i % 3) * 0.1);

                Long id = jdbcTemplate.queryForObject(INSERT_ROW, Long.class,
                        employeeId, employeeName, 1L, "一线", 2L, "缝制",
                        orderId, orderCode, processVersionId, processNo, processInfoId,
                        processNo, processName, colors[i % colors.length], sizes[i % sizes.length],
                        price, total, date);
                ReportingRow row = new ReportingRow(
                        id, employeeId, employNo, employeeName, 1L, "一线", 2L, "缝制",
                        orderId, orderCode, processVersionId, processNo, processInfoId,
                        processNo, processName, colors[i % colors.length], sizes[i % sizes.length],
                        price, total, date);
                appendEvent(row, "INSERT", 1);
            }
            return rows;
        });
    }

    /**
     * 复制一条已存在的事件，用于演示「重复投递会让增量聚合重复累加」。
     *
     * @return 源事件与新事件 ID
     */
    public Map<String, Object> duplicateLatestEvent() {
        List<Long> source = jdbcTemplate.queryForList(
                "select id from report_lab.fact_change_event order by id limit 1", Long.class);
        if (source.isEmpty()) {
            throw new IllegalStateException("没有可复制的事件，请先新增报工");
        }
        Long sourceId = source.get(0);
        Long newId = jdbcTemplate.queryForObject("""
                insert into report_lab.fact_change_event
                    (fact_type, fact_id, event_type, biz_date, schema_version, delta_json)
                select fact_type, fact_id, event_type, biz_date, schema_version, delta_json
                  from report_lab.fact_change_event
                 where id = ?
                returning id
                """, Long.class, sourceId);
        return Map.of("sourceEventId", sourceId, "newEventId", newId);
    }

    /**
     * 查询报工事实，可按生产单过滤。
     *
     * @param orderId 生产单 ID，可空
     * @return 报工行
     */
    public List<Map<String, Object>> listFacts(Long orderId) {
        if (orderId == null) {
            return jdbcTemplate.queryForList("""
                    select w.*, e.employee_no
                      from report_lab.reporting_work w
                      left join report_lab.employee e on e.id = w.employee_id
                     order by w.id desc
                     limit 200
                    """);
        }
        return jdbcTemplate.queryForList("""
                select w.*, e.employee_no
                  from report_lab.reporting_work w
                  left join report_lab.employee e on e.id = w.employee_id
                 where w.produce_order_id = ?
                 order by w.id desc
                 limit 200
                """, orderId);
    }

    private void appendEvent(ReportingRow row, String eventType, int sign) {
        ReportDelta delta = ReportDeltaFactory.build(row, sign);
        jdbcTemplate.update(INSERT_EVENT,
                row.id(), eventType, row.reportingDate(), toJson(delta));
    }

    private String toJson(ReportDelta delta) {
        return objectMapper.writeValueAsString(delta);
    }

    private ReportingRow requireRow(Long id) {
        List<ReportingRow> rows = jdbcTemplate.query(SELECT_ROW, ROW_MAPPER, id);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("报工不存在: " + id);
        }
        return rows.get(0);
    }

    private Map<String, Object> lookupProcess(Long processInfoId) {
        if (processInfoId == null || processInfoId <= 0) {
            return Map.of();
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select process_no, process_name from report_lab.process_info where id = ?", processInfoId);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    private String employeeName(Long employeeId) {
        List<String> names = jdbcTemplate.queryForList(
                "select employee_name from report_lab.employee where id = ?", String.class, employeeId);
        if (names.isEmpty()) {
            throw new IllegalArgumentException("员工不存在: " + employeeId);
        }
        return names.get(0);
    }

    private void validate(ReportingCommand command) {
        if (command == null || command.employeeId() == null) {
            throw new IllegalArgumentException("employeeId 不能为空");
        }
        if (command.orderId() == null) {
            throw new IllegalArgumentException("orderId 不能为空");
        }
        if (command.total() == null || command.total() <= 0) {
            throw new IllegalArgumentException("total 必须大于 0");
        }
        if (command.reportingDate() == null) {
            throw new IllegalArgumentException("reportingDate 不能为空");
        }
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static <T> T nz(T value, T fallback) {
        return value == null ? fallback : value;
    }

    private static final RowMapper<ReportingRow> ROW_MAPPER = (ResultSet rs, int index) -> {
        try {
            return new ReportingRow(
                    rs.getLong("id"),
                    rs.getLong("employee_id"),
                    rs.getString("employee_no"),
                    rs.getString("employee_name"),
                    rs.getLong("production_group_id"),
                    rs.getString("production_group_name"),
                    rs.getLong("section_id"),
                    rs.getString("section_name"),
                    rs.getLong("produce_order_id"),
                    rs.getString("produce_order_code"),
                    rs.getLong("process_version_id"),
                    rs.getString("process_no"),
                    rs.getLong("process_info_id"),
                    rs.getString("process_code"),
                    rs.getString("process_name"),
                    rs.getString("color_name"),
                    rs.getString("size_name"),
                    rs.getBigDecimal("work_price"),
                    rs.getInt("total"),
                    rs.getObject("reporting_date", LocalDate.class));
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        }
    };
}
