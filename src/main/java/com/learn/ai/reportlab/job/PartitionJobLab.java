package com.learn.ai.reportlab.job;

import com.learn.ai.reportlab.config.ReportLabProperties;
import com.learn.ai.reportlab.service.PartitionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 报表分区维护 Job。
 *
 * <p>启动时先校验 outbox 与聚合表确实是分区表（AutoTable/建表脚本可能建成普通表），
 * 校验通过后补齐当前与未来窗口；运行期每天补 outbox 次日分区、每月 25 日补聚合下月分区。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class PartitionJobLab implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PartitionJobLab.class);

    private final PartitionService partitionService;

    private final ReportLabProperties properties;

    public PartitionJobLab(PartitionService partitionService, ReportLabProperties properties) {
        this.partitionService = partitionService;
        this.properties = properties;
    }

    /** 启动校验 + 补齐分区；失败直接阻断启动，避免事件写到没有分区可用的表。 */
    @Override
    public void run(ApplicationArguments args) {
        partitionService.assertPartitioned(PartitionService.OUTBOX);
        for (String table : PartitionService.MONTHLY_TABLES) {
            partitionService.assertPartitioned(table);
        }
        LocalDate today = LocalDate.now();
        int dayAhead = Math.max(1, properties.getPartition().getDayAhead());
        for (int i = 0; i <= dayAhead; i++) {
            partitionService.ensureDay(today.plusDays(i));
        }
        int monthAhead = Math.max(1, properties.getPartition().getMonthAhead());
        for (String table : PartitionService.MONTHLY_TABLES) {
            for (int i = 0; i <= monthAhead; i++) {
                partitionService.ensureMonth(table, today.plusMonths(i));
            }
        }
        log.info("报表分区初始化完成：outbox 天分区 + {} 张聚合表月分区", PartitionService.MONTHLY_TABLES.size());
    }

    /** 每天 00:05 补 outbox 当天与次日分区。 */
    @Scheduled(cron = "${report-lab.partition.outbox-cron:0 5 0 * * *}")
    public void ensureOutboxPartitions() {
        LocalDate today = LocalDate.now();
        try {
            partitionService.ensureDay(today);
            partitionService.ensureDay(today.plusDays(1));
        } catch (RuntimeException exception) {
            log.error("创建 outbox 分区失败", exception);
        }
    }

    /** 每月 25 日预建聚合下月分区。 */
    @Scheduled(cron = "${report-lab.partition.aggregate-cron:0 10 3 25 * *}")
    public void ensureAggregatePartitions() {
        LocalDate nextMonth = LocalDate.now().plusMonths(1);
        for (String table : PartitionService.MONTHLY_TABLES) {
            try {
                partitionService.ensureMonth(table, nextMonth);
            } catch (RuntimeException exception) {
                log.error("创建聚合分区失败：{}", table, exception);
            }
        }
    }
}
