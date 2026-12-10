-- 自然语言取数 Demo · 行级权限（PostgreSQL RLS）
--
-- 设计要点：
--   1. 应用层 scope 是第一道防线，RLS 是第二道；两者都做，不互斥；
--   2. 执行器在事务内 set_config('app.factory_ids', '1,2', true)；
--      true 表示事务级，事务结束自动失效，不污染连接池；
--   3. 未设置变量、空字符串或非法值时，策略返回 NULL，默认拒绝全部行；
--   4. force row level security 让表 owner 也受策略约束；
--      superuser / BYPASSRLS 角色仍会绕过，所以生产必须使用非 owner 只读账号。
--
-- 只读角色需要手工创建（密码走环境变量，不写进仓库）：
--
--   create role ai_query_ro login password :'ro_password'
--     nosuperuser nocreatedb nocreaterole noinherit;
--   grant connect on database ai_query to ai_query_ro;
--   grant usage on schema demo_mes to ai_query_ro;
--   grant select on all tables in schema demo_mes to ai_query_ro;
--   alter default privileges in schema demo_mes grant select on tables to ai_query_ro;
--
-- 验证：
--   set local app.factory_ids = '1';
--   select count(*) from demo_mes.mes_production_record; -- 只应返回 F1
--   reset app.factory_ids;
--   select count(*) from demo_mes.mes_production_record; -- 应为 0

-- ---------------------------------------------------------------------------
-- scope 表达式说明
--   string_to_array(nullif(current_setting('app.factory_ids', true), ''), ',')::int[]
--   未设置变量或为空字符串时得到 NULL，RLS 策略返回 NULL，默认拒绝全部行。
--   这里刻意不建 PL/pgSQL 函数，避免 SQL 初始化脚本在分号处被错误切分。
-- ---------------------------------------------------------------------------

-- ---------------------------------------------------------------------------
-- 工厂维度：按工厂 id 过滤
--
-- scope 解析不再查这张表，而是查元数据库 aq_factory_scope，避免“权限解析
-- 依赖受 RLS 保护的表”造成递归拒绝。工厂表本身也必须过滤，否则 viewer 会看到
-- 未授权工厂名称，或出现“一厂 0、三厂 0、二厂 460”这种误导结果。
-- ---------------------------------------------------------------------------

alter table demo_mes.mes_factory enable row level security;
alter table demo_mes.mes_factory force row level security;
drop policy if exists p_factory_scope on demo_mes.mes_factory;
create policy p_factory_scope on demo_mes.mes_factory
    for select
    using (
        id = any (
            string_to_array(nullif(current_setting('app.factory_ids', true), ''), ',')::int[]
        )
    );

-- ---------------------------------------------------------------------------
-- 产线、工单、生产记录、次品、停机：按 factory_id 过滤
-- ---------------------------------------------------------------------------

alter table demo_mes.mes_line enable row level security;
alter table demo_mes.mes_line force row level security;
drop policy if exists p_line_scope on demo_mes.mes_line;
create policy p_line_scope on demo_mes.mes_line
    for select
    using (
        factory_id = any (
            string_to_array(nullif(current_setting('app.factory_ids', true), ''), ',')::int[]
        )
    );

alter table demo_mes.mes_work_order enable row level security;
alter table demo_mes.mes_work_order force row level security;
drop policy if exists p_work_order_scope on demo_mes.mes_work_order;
create policy p_work_order_scope on demo_mes.mes_work_order
    for select
    using (
        factory_id = any (
            string_to_array(nullif(current_setting('app.factory_ids', true), ''), ',')::int[]
        )
    );

alter table demo_mes.mes_production_record enable row level security;
alter table demo_mes.mes_production_record force row level security;
drop policy if exists p_production_scope on demo_mes.mes_production_record;
create policy p_production_scope on demo_mes.mes_production_record
    for select
    using (
        factory_id = any (
            string_to_array(nullif(current_setting('app.factory_ids', true), ''), ',')::int[]
        )
    );

alter table demo_mes.mes_defect enable row level security;
alter table demo_mes.mes_defect force row level security;
drop policy if exists p_defect_scope on demo_mes.mes_defect;
create policy p_defect_scope on demo_mes.mes_defect
    for select
    using (
        factory_id = any (
            string_to_array(nullif(current_setting('app.factory_ids', true), ''), ',')::int[]
        )
    );

alter table demo_mes.mes_equipment_downtime enable row level security;
alter table demo_mes.mes_equipment_downtime force row level security;
drop policy if exists p_downtime_scope on demo_mes.mes_equipment_downtime;
create policy p_downtime_scope on demo_mes.mes_equipment_downtime
    for select
    using (
        factory_id = any (
            string_to_array(nullif(current_setting('app.factory_ids', true), ''), ',')::int[]
        )
    );

-- mes_product 是全局产品维度，不含工厂字段，不做 RLS。
