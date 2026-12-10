package com.query.ai.datasource;

import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 只读查询数据源注册表。
 *
 * <p>元数据库由 Spring 自动装配的 DataSource 负责；这里只管理取数用的查询库。
 * 每个查询库使用独立的小连接池，并强制 readOnly，避免分析查询占用业务库或元数据库连接。</p>
 *
 * <p>连接池设置 initializationFailTimeout=-1：数据源暂时不可用时应用仍能启动，
 * 查询请求会返回明确错误，而不是启动失败。</p>
 */
@Component
public class DataSourceRegistry {

    private final Map<String, HikariDataSource> pools = new LinkedHashMap<>();

    private final Map<String, JdbcTemplate> templates = new LinkedHashMap<>();

    private final QueryProperties properties;

    public DataSourceRegistry(QueryProperties properties) {
        this.properties = properties;
        try {
            properties.getDatasources().forEach(this::register);
        } catch (RuntimeException exception) {
            // 部分注册失败时关闭已创建的连接池，避免 Bean 初始化失败后泄漏。
            close();
            throw exception;
        }
    }

    private void register(String code, QueryProperties.Datasource datasource) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("aq-" + code);
        config.setJdbcUrl(datasource.getJdbcUrl());
        config.setUsername(datasource.getUsername());
        config.setPassword(datasource.getPassword());
        config.setReadOnly(true);
        config.setAutoCommit(true);
        config.setMaximumPoolSize(4);
        config.setMinimumIdle(0);
        config.setConnectionTimeout(5_000);
        config.setValidationTimeout(3_000);
        config.setInitializationFailTimeout(-1);

        HikariDataSource pool = new HikariDataSource(config);
        pools.put(code, pool);
        JdbcTemplate template = new JdbcTemplate(pool);
        int timeout = datasource.getQueryTimeoutSeconds() > 0
                ? datasource.getQueryTimeoutSeconds()
                : properties.getQuery().getQueryTimeoutSeconds();
        if (timeout > 0) {
            // 目录同步、scope 映射等非执行器调用也必须有语句超时。
            template.setQueryTimeout(timeout);
        }
        templates.put(code, template);
    }

    /**
     * 按编码获取查询数据源；不存在时快速失败。
     */
    public JdbcTemplate require(String code) {
        JdbcTemplate template = code == null ? null : templates.get(code);
        if (template == null) {
            throw new QueryException("DATASOURCE_NOT_FOUND", "datasource",
                    "数据源不存在或未配置：" + code);
        }
        return template;
    }

    /**
     * 返回配置了的数据源，不暴露密码。
     */
    public List<Map<String, Object>> describe() {
        List<Map<String, Object>> result = new ArrayList<>();
        properties.getDatasources().forEach((code, datasource) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", code);
            item.put("schema", datasource.getSchema());
            item.put("readOnly", true);
            item.put("maxReturnRows", datasource.getMaxReturnRows());
            item.put("maxScanRows", datasource.getMaxScanRows());
            item.put("queryTimeoutSeconds", datasource.getQueryTimeoutSeconds());
            result.add(item);
        });
        return result;
    }

    @PreDestroy
    public void close() {
        pools.values().forEach(HikariDataSource::close);
    }
}
