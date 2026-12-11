package com.query.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 取数配置：全局护栏阈值 + 只读数据源。
 *
 * <p>数据源密码来自环境变量占位，不落在代码或仓库里。</p>
 */
@ConfigurationProperties(prefix = "aq")
public class QueryProperties {

    private Query query = new Query();

    private Map<String, Datasource> datasources = new LinkedHashMap<>();

    private Eval eval = new Eval();

    public Query getQuery() {
        return query;
    }

    public Eval getEval() {
        return eval;
    }

    public void setEval(Eval eval) {
        this.eval = eval;
    }

    public void setQuery(Query query) {
        this.query = query;
    }

    public Map<String, Datasource> getDatasources() {
        return datasources;
    }

    public void setDatasources(Map<String, Datasource> datasources) {
        this.datasources = datasources;
    }

    /**
     * 取数数据源不存在时快速失败。
     */
    public Datasource requireDatasource(String code) {
        Datasource datasource = code == null ? null : datasources.get(code);
        if (datasource == null) {
            throw new IllegalArgumentException("数据源不存在或未配置：" + code);
        }
        return datasource;
    }

    /**
     * 全局护栏阈值。
     */
    public static class Query {

        private int maxSqlLength = 20000;

        private int maxReturnRows = 200;

        private int maxScanRows = 2000;

        private int queryTimeoutSeconds = 5;

        private int maxRepairAttempts = 2;

        private boolean explainPrecheck = true;

        private boolean explainFailClosed = true;

        private long maxEstimatedRows = 500_000L;

        private double maxEstimatedCost = 100_000.0;

        private String referenceDate = "2026-12-10";

        private String timezone = "Asia/Shanghai";

        private long streamTimeoutSeconds = 360;

        public int getMaxSqlLength() {
            return maxSqlLength;
        }

        public void setMaxSqlLength(int maxSqlLength) {
            this.maxSqlLength = maxSqlLength;
        }

        public int getMaxReturnRows() {
            return maxReturnRows;
        }

        public void setMaxReturnRows(int maxReturnRows) {
            this.maxReturnRows = maxReturnRows;
        }

        public int getMaxScanRows() {
            return maxScanRows;
        }

        public void setMaxScanRows(int maxScanRows) {
            this.maxScanRows = maxScanRows;
        }

        public int getQueryTimeoutSeconds() {
            return queryTimeoutSeconds;
        }

        public void setQueryTimeoutSeconds(int queryTimeoutSeconds) {
            this.queryTimeoutSeconds = queryTimeoutSeconds;
        }

        public int getMaxRepairAttempts() {
            return maxRepairAttempts;
        }

        public void setMaxRepairAttempts(int maxRepairAttempts) {
            this.maxRepairAttempts = maxRepairAttempts;
        }

        public boolean isExplainPrecheck() {
            return explainPrecheck;
        }

        public void setExplainPrecheck(boolean explainPrecheck) {
            this.explainPrecheck = explainPrecheck;
        }

        public boolean isExplainFailClosed() {
            return explainFailClosed;
        }

        public void setExplainFailClosed(boolean explainFailClosed) {
            this.explainFailClosed = explainFailClosed;
        }

        public long getMaxEstimatedRows() {
            return maxEstimatedRows;
        }

        public void setMaxEstimatedRows(long maxEstimatedRows) {
            this.maxEstimatedRows = maxEstimatedRows;
        }

        public double getMaxEstimatedCost() {
            return maxEstimatedCost;
        }

        public void setMaxEstimatedCost(double maxEstimatedCost) {
            this.maxEstimatedCost = maxEstimatedCost;
        }

        public String getReferenceDate() {
            return referenceDate;
        }

        public void setReferenceDate(String referenceDate) {
            this.referenceDate = referenceDate;
        }

        public String getTimezone() {
            return timezone;
        }

        public void setTimezone(String timezone) {
            this.timezone = timezone;
        }

        public long getStreamTimeoutSeconds() {
            return streamTimeoutSeconds;
        }

        public void setStreamTimeoutSeconds(long streamTimeoutSeconds) {
            this.streamTimeoutSeconds = streamTimeoutSeconds;
        }
    }

    /**
     * 评测配置。
     */
    public static class Eval {

        private boolean enabled = true;

        private String casesPath = "classpath:eval/cases-verified.jsonl";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getCasesPath() {
            return casesPath;
        }

        public void setCasesPath(String casesPath) {
            this.casesPath = casesPath;
        }
    }

    /**
     * 单个只读数据源。schema 允许配置多个，逗号分隔。
     */
    public static class Datasource {

        private String jdbcUrl;

        private String username;

        private String password;

        private String schema;

        private int maxReturnRows;

        private int maxScanRows;

        private int queryTimeoutSeconds;

        public String getJdbcUrl() {
            return jdbcUrl;
        }

        public void setJdbcUrl(String jdbcUrl) {
            this.jdbcUrl = jdbcUrl;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getSchema() {
            return schema;
        }

        public void setSchema(String schema) {
            this.schema = schema;
        }

        public int getMaxReturnRows() {
            return maxReturnRows;
        }

        public void setMaxReturnRows(int maxReturnRows) {
            this.maxReturnRows = maxReturnRows;
        }

        public int getMaxScanRows() {
            return maxScanRows;
        }

        public void setMaxScanRows(int maxScanRows) {
            this.maxScanRows = maxScanRows;
        }

        public int getQueryTimeoutSeconds() {
            return queryTimeoutSeconds;
        }

        public void setQueryTimeoutSeconds(int queryTimeoutSeconds) {
            this.queryTimeoutSeconds = queryTimeoutSeconds;
        }

        /**
         * 允许访问的 schema 集合；为空时拒绝所有表，避免默认放开。
         */
        public Set<String> schemaSet() {
            Set<String> result = new LinkedHashSet<>();
            if (schema == null || schema.isBlank()) {
                return result;
            }
            for (String item : schema.split(",")) {
                String normalized = item.trim().toLowerCase(Locale.ROOT);
                if (!normalized.isEmpty()) {
                    result.add(normalized);
                }
            }
            return result;
        }
    }
}
