package com.learn.ai.reportlab;

import com.learn.ai.reportlab.model.ReportingCommand;
import com.learn.ai.reportlab.model.ReportingRow;
import com.learn.ai.reportlab.service.BackfillService;
import com.learn.ai.reportlab.service.PartitionService;
import com.learn.ai.reportlab.service.RecomputeService;
import com.learn.ai.reportlab.service.ReportDeltaConsumerLab;
import com.learn.ai.reportlab.service.ReportQueryService;
import com.learn.ai.reportlab.service.ReportingWorkService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表缓存实验台接口。
 *
 * <p>挂在 {@code /lab/**} 下，不经过 ai-learn 的登录拦截器，方便用 curl/页面直接演练。
 * 每个接口只做参数转发，业务逻辑在各 Service。</p>
 */
@RestController
@RequestMapping("/lab")
public class ReportLabController {

    private final ReportingWorkService reportingWorkService;

    private final ReportDeltaConsumerLab consumer;

    private final ReportQueryService queryService;

    private final PartitionService partitionService;

    private final BackfillService backfillService;

    private final RecomputeService recomputeService;

    private final JdbcTemplate jdbcTemplate;

    public ReportLabController(ReportingWorkService reportingWorkService,
                               ReportDeltaConsumerLab consumer,
                               ReportQueryService queryService,
                               PartitionService partitionService,
                               BackfillService backfillService,
                               RecomputeService recomputeService,
                               JdbcTemplate jdbcTemplate) {
        this.reportingWorkService = reportingWorkService;
        this.consumer = consumer;
        this.queryService = queryService;
        this.partitionService = partitionService;
        this.backfillService = backfillService;
        this.recomputeService = recomputeService;
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 模块状态。 */
    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("consumerEnabled", consumer.isEnabled());
        result.put("lag", queryService.lag());
        return result;
    }

    /** 下拉数据：员工与工序。 */
    @GetMapping("/options")
    public Map<String, Object> options() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("employees", jdbcTemplate.queryForList(
                "select id, employee_no, employee_name from report_lab.employee order by id"));
        result.put("processes", jdbcTemplate.queryForList(
                "select id, process_id, process_no, process_name, first_process, complete_process from report_lab.process_info order by id"));
        return result;
    }

    /** 新增报工（写事实 + outbox）。 */
    @PostMapping("/reporting")
    public ReportingRow addReporting(@RequestBody ReportingCommand command) {
        return reportingWorkService.add(command);
    }

    /** 批量造报工与事件，用于并发消费实验。 */
    @PostMapping("/reporting/batch")
    public Map<String, Object> addBatch(@RequestParam(defaultValue = "100") int count,
                                        @RequestParam(defaultValue = "900001") Long orderId,
                                        @RequestParam(defaultValue = "PO-666") String orderCode) {
        int created = reportingWorkService.addBatch(count, orderId, orderCode);
        return Map.of("created", created, "orderId", orderId);
    }

    /** 多 worker 并发消费实验。 */
    @PostMapping("/consumer/race")
    public Map<String, Object> race(@RequestParam(defaultValue = "2") int workers,
                                    @RequestParam(defaultValue = "20") int batch,
                                    @RequestParam(defaultValue = "true") boolean skipLocked,
                                    @RequestParam(defaultValue = "0") long slowMs,
                                    @RequestParam(defaultValue = "true") boolean pauseAuto) {
        return consumer.race(workers, batch, skipLocked, slowMs, pauseAuto);
    }

    /** 复制一条事件，演示重复投递对增量聚合的影响（反例）。 */
    @PostMapping("/events/duplicate")
    public Map<String, Object> duplicateEvent() {
        return reportingWorkService.duplicateLatestEvent();
    }

    /** 修改报工数量（拆旧值负数 + 新值正数两条事件）。 */
    @PostMapping("/reporting/{id}/total")
    public ReportingRow modifyTotal(@PathVariable Long id,
                                    @RequestParam Integer total,
                                    @RequestParam(required = false) LocalDate date) {
        return reportingWorkService.modifyTotal(id, total, date);
    }

    /** 删除报工（负增量 + 物理删除）。 */
    @PostMapping("/reporting/{id}/delete")
    public Map<String, Object> deleteReporting(@PathVariable Long id) {
        reportingWorkService.delete(id);
        return Map.of("deleted", id);
    }

    /** 查询报工事实。 */
    @GetMapping("/reporting")
    public List<Map<String, Object>> listReporting(@RequestParam(required = false) Long orderId) {
        return reportingWorkService.listFacts(orderId);
    }

    /** 查看 outbox 事件。 */
    @GetMapping("/events")
    public List<Map<String, Object>> events(@RequestParam(defaultValue = "20") int limit) {
        return queryService.events(limit);
    }

    /** 消费滞后指标。 */
    @GetMapping("/lag")
    public Map<String, Object> lag() {
        return queryService.lag();
    }

    /** 手动触发一轮消费。 */
    @PostMapping("/consumer/run")
    public Map<String, Object> runConsumer(@RequestParam(required = false) Integer batch) {
        int consumed = consumer.consumeNow(batch);
        return Map.of("consumed", consumed);
    }

    /** 启停消费者。 */
    @PostMapping("/consumer/enabled")
    public Map<String, Object> toggleConsumer(@RequestParam boolean enabled) {
        consumer.setEnabled(enabled);
        return Map.of("consumerEnabled", consumer.isEnabled());
    }

    /** 查看某个生产单的日聚合。 */
    @GetMapping("/aggregate")
    public Map<String, Object> aggregate(@RequestParam Long orderId) {
        return queryService.aggregates(orderId);
    }

    /** 对账：事实 vs 聚合。 */
    @GetMapping("/compare")
    public Map<String, Object> compare(@RequestParam Long orderId) {
        return queryService.compare(orderId);
    }

    /** 查看分区清单。 */
    @GetMapping("/partitions")
    public List<Map<String, Object>> partitions() {
        return partitionService.listPartitions();
    }

    /** 手动补分区（例如演示跨月）。 */
    @PostMapping("/partitions/ensure")
    public Map<String, Object> ensurePartitions(@RequestParam(defaultValue = "1") int days,
                                                @RequestParam(defaultValue = "1") int months) {
        LocalDate today = LocalDate.now();
        for (int i = 0; i <= Math.max(0, days); i++) {
            partitionService.ensureDay(today.plusDays(i));
        }
        for (String table : PartitionService.MONTHLY_TABLES) {
            for (int i = 0; i <= Math.max(0, months); i++) {
                partitionService.ensureMonth(table, today.plusMonths(i));
            }
        }
        return Map.of("ensured", true);
    }

    /** 覆盖式回填某个日期区间。 */
    @PostMapping("/backfill")
    public Map<String, Object> backfill(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return backfillService.backfill(from, to);
    }

    /** 查看重算任务。 */
    @GetMapping("/recompute/tasks")
    public List<Map<String, Object>> recomputeTasks() {
        return recomputeService.listTasks();
    }

    /** 执行可自动修复的重算任务。 */
    @PostMapping("/recompute/run")
    public Map<String, Object> runRecompute() {
        return Map.of("done", recomputeService.runPending());
    }

    /** 人工指定工序修复一条重算任务。 */
    @PostMapping("/recompute/fix")
    public Map<String, Object> fixRecompute(@RequestParam Long taskId,
                                            @RequestParam Long processInfoId) {
        int updated = recomputeService.fix(taskId, processInfoId);
        return Map.of("updatedFacts", updated);
    }
}
