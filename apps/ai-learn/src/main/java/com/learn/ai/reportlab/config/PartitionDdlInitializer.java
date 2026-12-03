package com.learn.ai.reportlab.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 建分区函数。
 *
 * <p>plpgsql 函数体里有大量分号，放进 schema 脚本会被 Spring 的脚本解析器拆断，
 * 所以改为启动时用 JdbcTemplate 逐条执行；函数本身 {@code create or replace} 幂等。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PartitionDdlInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PartitionDdlInitializer.class);

    private static final String ENSURE_DAY = """
            create or replace function report_lab.ensure_day_partition(p_parent text, p_day date)
                returns void
                language plpgsql
            as $$
            declare
                v_parent_oid oid;
                v_schema     text;
                v_table      text;
                v_partition  text;
            begin
                v_parent_oid := to_regclass(p_parent)::oid;
                if v_parent_oid is null then
                    raise notice '表 % 不存在，跳过分区创建', p_parent;
                    return;
                end if;
                if not exists (select 1 from pg_partitioned_table where partrelid = v_parent_oid) then
                    raise exception '表 % 不是分区表，请先执行分区改造', p_parent;
                end if;
                v_schema := split_part(p_parent, '.', 1);
                v_table := split_part(p_parent, '.', 2);
                v_partition := v_table || '_' || to_char(p_day, 'YYYYMMDD');
                perform pg_advisory_xact_lock(hashtext(p_parent || '.partition'));
                if to_regclass(format('%I.%I', v_schema, v_partition)) is not null then
                    return;
                end if;
                execute format('create table %I.%I partition of %s for values from (%L) to (%L)',
                               v_schema, v_partition, p_parent, p_day, p_day + 1);
            end
            $$
            """;

    private static final String ENSURE_MONTH = """
            create or replace function report_lab.ensure_month_partition(p_parent text, p_month date)
                returns void
                language plpgsql
            as $$
            declare
                v_parent_oid oid;
                v_schema     text;
                v_table      text;
                v_month_start date;
                v_month_end   date;
                v_partition   text;
            begin
                v_parent_oid := to_regclass(p_parent)::oid;
                if v_parent_oid is null then
                    raise notice '表 % 不存在，跳过分区创建', p_parent;
                    return;
                end if;
                if not exists (select 1 from pg_partitioned_table where partrelid = v_parent_oid) then
                    raise exception '表 % 不是分区表，请先执行分区改造', p_parent;
                end if;
                v_schema := split_part(p_parent, '.', 1);
                v_table := split_part(p_parent, '.', 2);
                v_month_start := date_trunc('month', p_month)::date;
                v_month_end := (v_month_start + interval '1 month')::date;
                v_partition := v_table || '_' || to_char(v_month_start, 'YYYYMM');
                perform pg_advisory_xact_lock(hashtext(p_parent || '.partition'));
                if to_regclass(format('%I.%I', v_schema, v_partition)) is not null then
                    return;
                end if;
                execute format('create table %I.%I partition of %s for values from (%L) to (%L)',
                               v_schema, v_partition, p_parent, v_month_start, v_month_end);
            end
            $$
            """;

    private final JdbcTemplate jdbcTemplate;

    public PartitionDdlInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute(ENSURE_DAY);
        jdbcTemplate.execute(ENSURE_MONTH);
        log.info("报表分区函数已就绪");
    }
}
