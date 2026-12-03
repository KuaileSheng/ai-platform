package com.learn.ai.reportlab.service;

import com.learn.ai.reportlab.config.ReportLabProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 报表增量消费者（编排层）。
 *
 * <p>定时任务和手动触发都委托给 {@link ReportDeltaWorker}；另外提供
 * {@link #race(int, int, boolean, long, boolean)} 在单进程内并发起多个 worker，
 * 用来观察 {@code for update skip locked} 的分流效果。</p>
 */
@Service
public class ReportDeltaConsumerLab {

    private static final Logger log = LoggerFactory.getLogger(ReportDeltaConsumerLab.class);

    /** 单个 worker 一次 race 最多消费的批次数，防止死循环。 */
    private static final int MAX_ROUNDS = 1000;

    private final JdbcTemplate jdbcTemplate;

    private final ReportLabProperties properties;

    private final ReportDeltaWorker worker;

    /** 运行期开关：关掉后定时任务不再消费，用于观察事件积压。 */
    private volatile boolean enabled;

    public ReportDeltaConsumerLab(JdbcTemplate jdbcTemplate,
                                  ObjectMapper objectMapper,
                                  TransactionTemplate transactionTemplate,
                                  ReportLabProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.worker = new ReportDeltaWorker(jdbcTemplate, objectMapper, transactionTemplate,
                properties.getConsumer().getWindowDays());
        this.enabled = properties.getConsumer().isEnabled();
    }

    /** 定时消费；失败整批回滚，事件保留重试。 */
    @Scheduled(fixedDelayString = "${report-lab.consumer.fixed-delay-ms:2000}")
    public void scheduledConsume() {
        if (!enabled) {
            return;
        }
        try {
            ReportDeltaWorker.ConsumptionResult result = worker.consumeOnce(
                    properties.getConsumer().getBatchSize(), true, 0);
            if (!result.ids().isEmpty()) {
                log.info("报表增量消费完成，events={}, retries={}", result.ids().size(), result.retries());
            }
        } catch (RuntimeException exception) {
            log.error("报表增量消费失败，事件保留待重试", exception);
        }
    }

    /**
     * 手动触发一轮消费。
     *
     * @param batchSize 本批最多处理多少条，空值取配置
     * @return 本批消费的事件数
     */
    public int consumeNow(Integer batchSize) {
        int limit = batchSize == null || batchSize <= 0
                ? properties.getConsumer().getBatchSize()
                : Math.min(batchSize, 5000);
        return worker.consumeOnce(limit, true, 0).ids().size();
    }

    /**
     * 多 worker 并发消费实验。
     *
     * <p>每个 worker 循环抢批直到没有事件；统计各 worker 条数、总条数、去重后条数与
     * 重复数。{@code skipLocked=false} 时退化为 {@code for update}，其它 worker 会被行锁
     * 阻塞，用于对比「有/没有 skip locked」的吞吐差异。</p>
     *
     * @param workers    并发 worker 数（1~8）
     * @param batchSize  每个 worker 每批条数（1~500）
     * @param skipLocked 是否使用 skip locked
     * @param slowMs     每条事件的模拟处理耗时（0~200ms）
     * @param pauseAuto  实验期间是否临时暂停定时消费者
     * @return 实验结果
     */
    public Map<String, Object> race(int workers, int batchSize, boolean skipLocked,
                                    long slowMs, boolean pauseAuto) {
        int workerCount = Math.max(1, Math.min(workers, 8));
        int batch = Math.max(1, Math.min(batchSize, 500));
        long delay = Math.max(0, Math.min(slowMs, 200));
        boolean previous = enabled;
        if (pauseAuto) {
            enabled = false;
        }
        ExecutorService pool = Executors.newFixedThreadPool(workerCount);
        CountDownLatch start = new CountDownLatch(1);
        long begin = System.currentTimeMillis();
        List<Future<List<Long>>> futures = new ArrayList<>(workerCount);
        AtomicInteger retries = new AtomicInteger();
        try {
            for (int i = 0; i < workerCount; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    List<Long> consumed = new ArrayList<>();
                    for (int round = 0; round < MAX_ROUNDS; round++) {
                        ReportDeltaWorker.ConsumptionResult roundResult =
                                worker.consumeOnce(batch, skipLocked, delay);
                        retries.addAndGet(roundResult.retries());
                        if (roundResult.ids().isEmpty()) {
                            break;
                        }
                        consumed.addAll(roundResult.ids());
                    }
                    return consumed;
                }));
            }
            start.countDown();

            List<Integer> perWorker = new ArrayList<>(workerCount);
            Set<Long> distinct = new LinkedHashSet<>();
            int total = 0;
            int duplicates = 0;
            for (Future<List<Long>> future : futures) {
                List<Long> ids = future.get();
                perWorker.add(ids.size());
                total += ids.size();
                for (Long id : ids) {
                    if (!distinct.add(id)) {
                        duplicates++;
                    }
                }
            }
            long elapsed = System.currentTimeMillis() - begin;

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("workers", workerCount);
            result.put("batchSize", batch);
            result.put("skipLocked", skipLocked);
            result.put("slowMs", delay);
            result.put("elapsedMs", elapsed);
            result.put("perWorkerConsumed", perWorker);
            result.put("totalConsumed", total);
            result.put("distinctConsumed", distinct.size());
            result.put("duplicates", duplicates);
            result.put("retries", retries.get());
            return result;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("并发消费实验被中断", exception);
        } catch (ExecutionException exception) {
            throw new IllegalStateException("并发消费实验失败: " + exception.getCause(), exception);
        } finally {
            pool.shutdownNow();
            if (pauseAuto) {
                enabled = previous;
            }
        }
    }

    /**
     * 启停消费者。
     *
     * @param value true 开启
     */
    public void setEnabled(boolean value) {
        this.enabled = value;
    }

    /**
     * 当前是否启用。
     *
     * @return 启用状态
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 当前积压事件数（供页面显示）。
     *
     * @return 未消费事件数
     */
    public long pendingEvents() {
        Long pending = jdbcTemplate.queryForObject(
                "select count(*) from report_lab.fact_change_event", Long.class);
        return pending == null ? 0L : pending;
    }
}
