package com.learn.ai.reportlab.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 报表缓存实验台配置。
 *
 * <p>消费者参数可在 application.yml 的 {@code report-lab.*} 下调整，改完重启生效；
 * 运行期还可用 {@code POST /lab/consumer/enabled} 临时启停消费者做实验。</p>
 */
@ConfigurationProperties(prefix = "report-lab")
public class ReportLabProperties {

    /** 消费者参数。 */
    private Consumer consumer = new Consumer();

    /** 分区维护参数。 */
    private Partition partition = new Partition();

    public Consumer getConsumer() {
        return consumer;
    }

    public void setConsumer(Consumer consumer) {
        this.consumer = consumer;
    }

    public Partition getPartition() {
        return partition;
    }

    public void setPartition(Partition partition) {
        this.partition = partition;
    }

    /** 增量消费者配置。 */
    public static class Consumer {

        /** 启动时是否自动消费；关掉后只能手动触发，适合观察事件积压。 */
        private boolean enabled = true;

        /** 调度间隔，毫秒。 */
        private long fixedDelayMs = 2000;

        /** 每批最多消费事件数。 */
        private int batchSize = 100;

        /** 只消费最近 N 天内创建的事件，模拟生产实现的 7 天窗口。 */
        private int windowDays = 7;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getFixedDelayMs() {
            return fixedDelayMs;
        }

        public void setFixedDelayMs(long fixedDelayMs) {
            this.fixedDelayMs = fixedDelayMs;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public int getWindowDays() {
            return windowDays;
        }

        public void setWindowDays(int windowDays) {
            this.windowDays = windowDays;
        }
    }

    /** 分区维护配置。 */
    public static class Partition {

        /** 启动时向前预建的天分区数量（outbox）。 */
        private int dayAhead = 1;

        /** 启动时提前预建的月分区数量（聚合表）。 */
        private int monthAhead = 1;

        public int getDayAhead() {
            return dayAhead;
        }

        public void setDayAhead(int dayAhead) {
            this.dayAhead = dayAhead;
        }

        public int getMonthAhead() {
            return monthAhead;
        }

        public void setMonthAhead(int monthAhead) {
            this.monthAhead = monthAhead;
        }
    }
}
