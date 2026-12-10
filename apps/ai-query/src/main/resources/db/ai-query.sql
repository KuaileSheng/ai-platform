-- 自然语言取数 Demo · 业务元数据表
-- 说明：
--   1. 框架表 ai_* 由 backend 的 classpath:db/ai-platform.sql 维护，本文件不重复创建；
--   2. 本文件只维护 aq_* 业务表，脚本必须幂等；
--   3. 密码不落库，只存环境变量/密钥引用 secret_ref。

-- ---------------------------------------------------------------------------
-- 数据源
-- ---------------------------------------------------------------------------

create table if not exists aq_datasource (
    id                    bigserial primary key,
    code                  varchar(50) not null unique,
    name                  varchar(100) not null,
    jdbc_url              varchar(500) not null,
    username              varchar(100) not null,
    secret_ref            varchar(200) not null,
    dialect               varchar(20) not null default 'postgresql',
    allowed_schemas       text not null default '',
    max_return_rows       integer not null default 200,
    max_scan_rows         integer not null default 2000,
    query_timeout_seconds integer not null default 5,
    read_only             boolean not null default true,
    enabled               boolean not null default true,
    created_at            timestamptz not null default now()
);
comment on table aq_datasource is '取数数据源配置';
comment on column aq_datasource.secret_ref is '密码引用，例如环境变量名 AQ_DEMO_DB_PASSWORD，不存明文';
comment on column aq_datasource.allowed_schemas is '允许访问的 schema，逗号分隔；为空表示只允许非系统 schema';

-- ---------------------------------------------------------------------------
-- 目录元数据
-- ---------------------------------------------------------------------------

create table if not exists aq_table_meta (
    id               bigserial primary key,
    datasource_id    bigint not null references aq_datasource (id) on delete cascade,
    schema_name      varchar(100) not null,
    table_name       varchar(100) not null,
    display_name     varchar(200),
    description      text,
    row_scope_column varchar(100),
    sensitivity      varchar(20) not null default 'NORMAL',
    enabled          boolean not null default true,
    synced_at        timestamptz,
    unique (datasource_id, schema_name, table_name)
);
comment on table aq_table_meta is '表级目录元数据，由 CatalogService 从查询库同步并可人工补充';
comment on column aq_table_meta.row_scope_column is '行级权限列，例如 factory_id；为空表示无行级策略';
comment on column aq_table_meta.sensitivity is '敏感级别：NORMAL / SENSITIVE / SECRET';

create table if not exists aq_column_meta (
    id            bigserial primary key,
    table_id      bigint not null references aq_table_meta (id) on delete cascade,
    column_name   varchar(100) not null,
    display_name  varchar(200),
    data_type     varchar(100),
    description   text,
    synonyms      text,
    is_pii        boolean not null default false,
    enabled       boolean not null default true,
    unique (table_id, column_name)
);
comment on table aq_column_meta is '列级目录元数据，供 Schema Linking 与列白名单使用';
comment on column aq_column_meta.is_pii is '是否个人信息列，默认不暴露给模型';

-- ---------------------------------------------------------------------------
-- 语义层
-- ---------------------------------------------------------------------------

create table if not exists aq_metric (
    id                   bigserial primary key,
    datasource_id        bigint not null references aq_datasource (id) on delete cascade,
    code                 varchar(80) not null,
    name                 varchar(100) not null,
    description          text,
    expression           text not null,
    base_table           varchar(200),
    grain                varchar(50) not null default 'record',
    default_time_column  varchar(100),
    unit                 varchar(30),
    additive             boolean not null default true,
    version              integer not null default 1,
    enabled              boolean not null default true,
    unique (datasource_id, code)
);
comment on table aq_metric is '指标注册表：指标是运行时可校验的契约，不是文档';
comment on column aq_metric.expression is 'SQL 聚合表达式，例如 sum(good_qty) / nullif(sum(output_qty), 0)';
comment on column aq_metric.base_table is '指标依赖的主事实表，供 Schema Linking 使用';
comment on column aq_metric.version is '口径版本，写入查询审计，保证历史可复现';

-- M2 增量：存量库补列，保持脚本幂等。
alter table aq_metric add column if not exists base_table varchar(200);

create table if not exists aq_metric_synonym (
    metric_id  bigint not null references aq_metric (id) on delete cascade,
    synonym    varchar(100) not null,
    primary key (metric_id, synonym)
);
comment on table aq_metric_synonym is '指标同义词，例如 良率/合格率';

create table if not exists aq_dimension (
    id             bigserial primary key,
    datasource_id  bigint not null references aq_datasource (id) on delete cascade,
    code           varchar(80) not null,
    name           varchar(100) not null,
    column_ref     varchar(200) not null,
    synonyms       text,
    description    text,
    enabled        boolean not null default true,
    unique (datasource_id, code)
);
comment on table aq_dimension is '可分析维度：工厂、产线、产品、日期、班次';
comment on column aq_dimension.column_ref is '维度对应的表.列，例如 demo_mes.mes_factory.name';

create table if not exists aq_join_hint (
    id              bigserial primary key,
    datasource_id   bigint not null references aq_datasource (id) on delete cascade,
    left_table      varchar(200) not null,
    right_table     varchar(200) not null,
    join_condition  text not null,
    cardinality     varchar(30) not null default 'MANY_TO_ONE',
    description     text,
    enabled         boolean not null default true,
    unique (datasource_id, left_table, right_table, join_condition)
);
comment on table aq_join_hint is 'JOIN 图：告诉模型表之间如何连接、基数是什么，防止扇出';
comment on column aq_join_hint.cardinality is 'ONE_TO_ONE / ONE_TO_MANY / MANY_TO_ONE / MANY_TO_MANY';

-- ---------------------------------------------------------------------------
-- 会话、轮次、审计
-- ---------------------------------------------------------------------------

create table if not exists aq_query_session (
    id             bigserial primary key,
    username       varchar(100) not null,
    datasource_id  bigint not null references aq_datasource (id),
    title          varchar(200) not null,
    created_at     timestamptz not null default now(),
    updated_at     timestamptz not null default now()
);
comment on table aq_query_session is '取数会话；不复用通用聊天 ai_chat_session';

create table if not exists aq_query_turn (
    id                   bigserial primary key,
    session_id           bigint not null references aq_query_session (id) on delete cascade,
    seq                  integer not null,
    question             text not null,
    normalized_question  text,
    plan_json            text,
    sql_text             text,
    sql_hash             varchar(64),
    status               varchar(20) not null default 'RUNNING',
    row_count            integer,
    truncated            boolean not null default false,
    duration_ms          bigint,
    model_name           varchar(200),
    prompt_version       varchar(50),
    semantic_version     varchar(50),
    error_code           varchar(80),
    error_stage          varchar(30),
    created_at           timestamptz not null default now(),
    unique (session_id, seq)
);
comment on table aq_query_turn is '取数轮次：保存 Plan、SQL、模型与版本，支持复盘';
comment on column aq_query_turn.sql_hash is 'SQL 哈希，用于去重与评测比对';
comment on column aq_query_turn.prompt_version is '生成本轮 SQL 使用的 Prompt 版本';
comment on column aq_query_turn.semantic_version is '本轮使用的语义层版本快照';

create table if not exists aq_query_audit_event (
    id             bigserial primary key,
    turn_id        bigint not null references aq_query_turn (id) on delete cascade,
    username       varchar(100) not null,
    datasource_id  bigint not null references aq_datasource (id),
    phase          varchar(30) not null,
    decision       varchar(20) not null,
    detail_json    text,
    created_at     timestamptz not null default now()
);
comment on table aq_query_audit_event is '阶段级审计，只追加，不提供更新/删除接口';
comment on column aq_query_audit_event.phase is 'input/link/plan/generate/guard/execute/summary';

-- ---------------------------------------------------------------------------
-- 行级权限
-- ---------------------------------------------------------------------------

create table if not exists aq_user_scope (
    id             bigserial primary key,
    username       varchar(100) not null,
    datasource_id  bigint not null references aq_datasource (id) on delete cascade,
    scope_type     varchar(20) not null check (scope_type in ('FACTORY', 'ALL')),
    scope_value    varchar(100) not null default '',
    unique (username, datasource_id, scope_type, scope_value)
);
comment on table aq_user_scope is '用户行级权限；每次请求实时解析，不缓存在登录态';
comment on column aq_user_scope.scope_type is 'FACTORY 表示限定工厂，ALL 表示全部';
comment on column aq_user_scope.scope_value is '工厂编码，例如 F1；ALL 时为空字符串';

-- ---------------------------------------------------------------------------
-- 评测
-- ---------------------------------------------------------------------------

create table if not exists aq_eval_case (
    id              bigserial primary key,
    case_key        varchar(50) not null unique,
    question        text not null,
    datasource_code varchar(50) not null,
    tags            text,
    expected_json   text,
    status          varchar(20) not null default 'draft',
    notes           text,
    created_at      timestamptz not null default now()
);
comment on table aq_eval_case is '评测用例；仓库 cases.jsonl 为初始来源，数据库为运行时可编辑来源';

create table if not exists aq_eval_run (
    id                bigserial primary key,
    started_at        timestamptz not null default now(),
    finished_at       timestamptz,
    model_name        varchar(200),
    prompt_version    varchar(50),
    semantic_version  varchar(50),
    total             integer not null default 0,
    passed            integer not null default 0,
    failed            integer not null default 0,
    report_json       text
);
comment on table aq_eval_run is '一次评测运行';

create table if not exists aq_eval_result (
    id             bigserial primary key,
    run_id         bigint not null references aq_eval_run (id) on delete cascade,
    case_key       varchar(50) not null,
    status         varchar(20) not null,
    failure_code   varchar(30),
    actual_json    text,
    duration_ms    bigint,
    created_at     timestamptz not null default now()
);
comment on table aq_eval_result is '单条评测结果与失败分类';

-- ---------------------------------------------------------------------------
-- 工厂编码 → 工厂 id 映射
-- 说明：RLS 开启后，只读角色不能直接查工厂维度做映射，因此把映射放在元数据库。
-- MES 数据源在 M8 接入时由同步任务维护，演示库先用固定种子。
-- ---------------------------------------------------------------------------

create table if not exists aq_factory_scope (
    id             bigserial primary key,
    datasource_id  bigint not null references aq_datasource (id) on delete cascade,
    factory_code   varchar(50) not null,
    factory_id     bigint not null,
    unique (datasource_id, factory_code)
);
comment on table aq_factory_scope is '工厂编码到查询库工厂 id 的映射，供 RLS scope 解析使用';

-- ---------------------------------------------------------------------------
-- 种子：演示数据源
-- ---------------------------------------------------------------------------

insert into aq_datasource
    (id, code, name, jdbc_url, username, secret_ref, allowed_schemas,
     max_return_rows, max_scan_rows, query_timeout_seconds)
values
    (1, 'demo', '演示 MES 库',
     'jdbc:postgresql://127.0.0.1:5432/ai_query',
     'ai_query_ro', 'AQ_DEMO_DB_PASSWORD', 'demo_mes',
     200, 2000, 5)
on conflict (code) do update
set name = excluded.name,
    jdbc_url = excluded.jdbc_url,
    username = excluded.username,
    secret_ref = excluded.secret_ref,
    allowed_schemas = excluded.allowed_schemas,
    max_return_rows = excluded.max_return_rows,
    max_scan_rows = excluded.max_scan_rows,
    query_timeout_seconds = excluded.query_timeout_seconds;

-- ---------------------------------------------------------------------------
-- 种子：演示指标
-- ---------------------------------------------------------------------------

insert into aq_metric
    (id, datasource_id, code, name, description, expression, base_table, grain,
     default_time_column, unit, additive, version)
values
    (1, 1, 'output_qty', '产量', '产出数量，等于良品数加次品数', 'sum(output_qty)', 'demo_mes.mes_production_record', 'record', 'production_date', '件', true, 1),
    (2, 1, 'good_qty', '良品数', '良品数量', 'sum(good_qty)', 'demo_mes.mes_production_record', 'record', 'production_date', '件', true, 1),
    (3, 1, 'defect_qty', '次品数', '次品数量', 'sum(defect_qty)', 'demo_mes.mes_production_record', 'record', 'production_date', '件', true, 1),
    (4, 1, 'scrap_qty', '报废数', '报废数量，不计入产出', 'sum(scrap_qty)', 'demo_mes.mes_production_record', 'record', 'production_date', '件', true, 1),
    (5, 1, 'yield_rate', '良率', '良品数除以产出数量', 'sum(good_qty)::numeric / nullif(sum(output_qty), 0)', 'demo_mes.mes_production_record', 'record', 'production_date', 'ratio', false, 1),
    (6, 1, 'defect_rate', '次品率', '次品数除以产出数量', 'sum(defect_qty)::numeric / nullif(sum(output_qty), 0)', 'demo_mes.mes_production_record', 'record', 'production_date', 'ratio', false, 1),
    (7, 1, 'scrap_rate', '报废率', '报废数除以产出数量', 'sum(scrap_qty)::numeric / nullif(sum(output_qty), 0)', 'demo_mes.mes_production_record', 'record', 'production_date', 'ratio', false, 1)
on conflict (datasource_id, code) do update
set name = excluded.name,
    description = excluded.description,
    expression = excluded.expression,
    base_table = excluded.base_table,
    grain = excluded.grain,
    default_time_column = excluded.default_time_column,
    unit = excluded.unit,
    additive = excluded.additive,
    version = excluded.version;

-- 按指标编码解析 id，避免依赖种子行的固定主键。
insert into aq_metric_synonym (metric_id, synonym)
select m.id, v.synonym
  from (values
        ('output_qty', '产出'), ('output_qty', '生产数量'),
        ('good_qty', '合格数'), ('good_qty', '良品'),
        ('defect_qty', '不良数'), ('defect_qty', '不良品'),
        ('scrap_qty', '报废'), ('scrap_qty', '废品数'),
        ('yield_rate', '合格率'), ('yield_rate', '良品率'),
        ('defect_rate', '不良率'), ('defect_rate', '次品比'),
        ('scrap_rate', '废品率'), ('scrap_rate', '报废比例')
       ) as v(metric_code, synonym)
  join aq_metric m on m.code = v.metric_code and m.datasource_id = 1
on conflict do nothing;

-- ---------------------------------------------------------------------------
-- 种子：演示维度与 JOIN 图
-- ---------------------------------------------------------------------------

insert into aq_dimension (id, datasource_id, code, name, column_ref, synonyms) values
    (1, 1, 'factory', '工厂', 'demo_mes.mes_factory.name', '厂区,工厂名称'),
    (2, 1, 'line', '产线', 'demo_mes.mes_line.name', '生产线,线体'),
    (3, 1, 'product', '产品', 'demo_mes.mes_product.name', '款号,产品型号'),
    (4, 1, 'production_date', '生产日期', 'demo_mes.mes_production_record.production_date', '日期,天'),
    (5, 1, 'shift', '班次', 'demo_mes.mes_production_record.shift', '白班,夜班')
on conflict (datasource_id, code) do update
set name = excluded.name,
    column_ref = excluded.column_ref,
    synonyms = excluded.synonyms;

insert into aq_join_hint
    (datasource_id, left_table, right_table, join_condition, cardinality, description)
values
    (1, 'demo_mes.mes_production_record', 'demo_mes.mes_work_order',
     'mes_production_record.work_order_id = mes_work_order.id', 'MANY_TO_ONE', '生产记录属于工单'),
    (1, 'demo_mes.mes_work_order', 'demo_mes.mes_factory',
     'mes_work_order.factory_id = mes_factory.id', 'MANY_TO_ONE', '工单属于工厂'),
    (1, 'demo_mes.mes_work_order', 'demo_mes.mes_line',
     'mes_work_order.line_id = mes_line.id', 'MANY_TO_ONE', '工单属于产线'),
    (1, 'demo_mes.mes_work_order', 'demo_mes.mes_product',
     'mes_work_order.product_id = mes_product.id', 'MANY_TO_ONE', '工单生产产品'),
    (1, 'demo_mes.mes_defect', 'demo_mes.mes_production_record',
     'mes_defect.record_id = mes_production_record.id', 'MANY_TO_ONE', '次品明细属于生产记录')
on conflict do nothing;

-- ---------------------------------------------------------------------------
-- 种子：演示用户 scope
-- ---------------------------------------------------------------------------

insert into aq_user_scope (username, datasource_id, scope_type, scope_value) values
    ('demo', 1, 'FACTORY', 'F1'),
    ('viewer2', 1, 'FACTORY', 'F2'),
    ('admin', 1, 'ALL', '')
on conflict do nothing;

insert into aq_factory_scope (datasource_id, factory_code, factory_id) values
    (1, 'F1', 1),
    (1, 'F2', 2),
    (1, 'F3', 3)
on conflict (datasource_id, factory_code) do update
set factory_id = excluded.factory_id;

-- 种子行显式指定了 id，必须把序列推进到最大值之后，否则后续新增记录会主键冲突。
select setval(pg_get_serial_sequence('aq_datasource', 'id'),
              coalesce((select max(id) from aq_datasource), 1));
select setval(pg_get_serial_sequence('aq_metric', 'id'),
              coalesce((select max(id) from aq_metric), 1));
select setval(pg_get_serial_sequence('aq_dimension', 'id'),
              coalesce((select max(id) from aq_dimension), 1));
