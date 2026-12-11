package com.query.ai.guard;

import com.query.ai.config.QueryProperties;
import com.query.ai.error.QueryException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SqlGuardTest {

    private SqlGuard guard;

    private final Set<String> schemas = Set.of("demo_mes");

    @BeforeEach
    void setUp() {
        guard = new SqlGuard(new QueryProperties());
    }

    @Test
    void allowsSelectWithJoinAndAggregate() {
        GuardResult result = guard.check("""
                select f.name, sum(r.output_qty) as output_qty
                  from demo_mes.mes_production_record r
                  join demo_mes.mes_factory f on f.id = r.factory_id
                 group by f.name
                """, schemas);

        assertThat(result.tables()).contains("demo_mes.mes_production_record", "demo_mes.mes_factory");
        assertThat(result.functions()).contains("sum");
    }

    @Test
    void allowsCte() {
        GuardResult result = guard.check("""
                with t as (
                    select factory_id, sum(output_qty) as qty
                      from demo_mes.mes_production_record
                     group by factory_id
                )
                select * from t
                """, schemas);

        assertThat(result.tables()).contains("demo_mes.mes_production_record");
    }

    @Test
    void allowsScalarSelectWithoutTable() {
        GuardResult result = guard.check("select 1", schemas);
        assertThat(result.tables()).isEmpty();
    }

    @Test
    void rejectsDelete() {
        assertThatThrownBy(() -> guard.check(
                "delete from demo_mes.mes_production_record", schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_FORBIDDEN_STATEMENT");
    }

    @Test
    void rejectsMultipleStatements() {
        assertThatThrownBy(() -> guard.check("""
                select 1;
                drop table demo_mes.mes_production_record
                """, schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_MULTI_STATEMENT");
    }

    @Test
    void rejectsUnqualifiedTable() {
        assertThatThrownBy(() -> guard.check(
                "select * from mes_production_record", schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_TABLE_DENIED");
    }

    @Test
    void rejectsSystemSchema() {
        assertThatThrownBy(() -> guard.check(
                "select * from pg_catalog.pg_tables", schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_TABLE_DENIED");
    }

    @Test
    void rejectsSchemaOutsideAllowList() {
        assertThatThrownBy(() -> guard.check(
                "select * from public.aq_metric", schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_TABLE_DENIED");
    }

    @Test
    void rejectsForbiddenFunction() {
        assertThatThrownBy(() -> guard.check(
                "select pg_sleep(1)", schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_FUNCTION_DENIED");
    }

    @Test
    void rejectsSelectInto() {
        assertThatThrownBy(() -> guard.check("""
                select * into demo_mes.copy_table
                  from demo_mes.mes_production_record
                """, schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_FORBIDDEN_STATEMENT");
    }

    @Test
    void rejectsForUpdate() {
        assertThatThrownBy(() -> guard.check("""
                select * from demo_mes.mes_production_record for update
                """, schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_FORBIDDEN_STATEMENT");
    }

    @Test
    void rejectsCteNameCollisionBypass() {
        // CTE 名与系统表同名时，带 schema 的真实表不能被当成 CTE 跳过校验。
        assertThatThrownBy(() -> guard.check("""
                with pg_class as (select 1)
                select * from pg_catalog.pg_class
                """, schemas))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_TABLE_DENIED");
    }

    @Test
    void rejectsTableOutsideRegisteredWhitelist() {
        assertThatThrownBy(() -> guard.check(
                "select * from demo_mes.mes_production_record",
                schemas, Set.of("demo_mes.mes_work_order")))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_TABLE_DENIED");
    }

    @Test
    void allowsTableInRegisteredWhitelist() {
        GuardResult result = guard.check(
                "select * from demo_mes.mes_production_record",
                schemas, Set.of("demo_mes.mes_production_record"));
        assertThat(result.tables()).containsExactly("demo_mes.mes_production_record");
    }

    @Test
    void rejectsSensitiveOrUnregisteredColumn() {
        assertThatThrownBy(() -> guard.check(
                "select id_card_no from demo_mes.mes_production_record",
                schemas, Set.of("demo_mes.mes_production_record"), Set.of("output_qty")))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_COLUMN_DENIED");
    }

    @Test
    void allowsSelectAliasInOrderBy() {
        GuardResult result = guard.check(
                "select sum(output_qty) as total_qty from demo_mes.mes_production_record order by total_qty",
                schemas, Set.of("demo_mes.mes_production_record"), Set.of("output_qty"),
                Set.of("output_qty"));
        assertThat(result.columns()).contains("output_qty");
    }

    @Test
    void rejectsAliasShadowingSensitivePhysicalColumn() {
        assertThatThrownBy(() -> guard.check(
                "select id as id_card_no from demo_mes.mes_production_record "
                        + "where id_card_no like '1%'",
                schemas, Set.of("demo_mes.mes_production_record"), Set.of("id"),
                Set.of("id", "id_card_no")))
                .isInstanceOf(QueryException.class)
                .extracting("code").isEqualTo("SQL_COLUMN_DENIED");
    }

    @Test
    void allowsRegisteredColumn() {
        GuardResult result = guard.check(
                "select output_qty from demo_mes.mes_production_record",
                schemas, Set.of("demo_mes.mes_production_record"), Set.of("output_qty"));
        assertThat(result.columns()).contains("output_qty");
    }
}
