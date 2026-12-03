-- report-lab：报表缓存最小实验台。
--
-- 学习目标：报工事实 → outbox 事件 → 增量消费者 → 日聚合底稿 → 分区维护 → 回填对账。
-- 与生产实现保持同一套结构，去掉租户、逻辑删除、AutoTable 等企业外壳：
--   · fact_change_event 按 create_time 天分区
--   · production_output_daily / employee_output_daily 按 biz_date 月分区
--   · 子分区函数由 PartitionDdlInitializer 在启动时创建，PartitionJobLab 负责调用
--
-- 脚本必须幂等：应用每次启动都会执行。

create schema if not exists report_lab;

-- 主数据：员工、工序明细（process_info 用于演示工序键反查与重算任务）。
create table if not exists report_lab.employee (
    id            bigint      primary key,
    employee_no   varchar(64) not null unique,
    employee_name varchar(64) not null
);

create table if not exists report_lab.process_info (
    id               bigint      primary key,
    process_id       bigint      not null,
    process_no       varchar(32) not null,
    process_name     varchar(64) not null,
    first_process    boolean     not null default false,
    complete_process boolean     not null default false
);

-- 报工事实表（OLTP，一次报工一行）。
create table if not exists report_lab.reporting_work (
    id                    bigserial     primary key,
    employee_id           bigint        not null,
    employee_name         varchar(64)   not null,
    production_group_id   bigint        not null default 0,
    production_group_name varchar(64)   not null default '',
    section_id            bigint        not null default 0,
    section_name          varchar(64)   not null default '',
    produce_order_id      bigint        not null,
    produce_order_code    varchar(64)   not null default '',
    process_version_id    bigint        not null default 0,
    process_no            varchar(32)   not null default '',
    process_info_id       bigint        not null default 0,
    process_code          varchar(32)   not null default '',
    process_name          varchar(64)   not null default '',
    color_name            varchar(32)   not null default '',
    size_name             varchar(32)   not null default '',
    work_price            numeric(12, 4) not null default 0,
    total                 int           not null default 0,
    reporting_date        date          not null,
    create_time           timestamptz   not null default now(),
    update_time           timestamptz   not null default now()
);

-- outbox：按 create_time 天分区，主键必须包含分区键。
create table if not exists report_lab.fact_change_event (
    id             bigserial,
    fact_type      varchar(32)  not null,
    fact_id        bigint       not null,
    event_type     varchar(16)  not null,
    biz_date       date         not null,
    schema_version int          not null default 2,
    delta_json     jsonb        not null,
    create_time    timestamptz  not null default now(),
    primary key (id, create_time)
) partition by range (create_time);

create index if not exists idx_fce_fact on report_lab.fact_change_event (fact_type, fact_id);
create index if not exists idx_fce_time on report_lab.fact_change_event (create_time, id);

-- 生产日聚合（不含员工，按工段/工序/订单维度）。
create table if not exists report_lab.production_output_daily (
    id                    bigserial,
    biz_date              date          not null,
    production_group_id   bigint        not null default 0,
    production_group_name varchar(64)   not null default '',
    section_id            bigint        not null default 0,
    section_name          varchar(64)   not null default '',
    process_version_id    bigint        not null default 0,
    process_no            varchar(32)   not null default '',
    process_info_id       bigint        not null default 0,
    produce_order_id      bigint        not null default 0,
    produce_order_code    varchar(64)   not null default '',
    total                 int           not null default 0,
    ticket_total          int           not null default 0,
    report_count          int           not null default 0,
    row_version           bigint        not null default 0,
    create_time           timestamptz   not null default now(),
    update_time           timestamptz   not null default now(),
    primary key (id, biz_date),
    unique (biz_date, production_group_id, section_id, process_version_id, process_no, produce_order_id)
) partition by range (biz_date);

-- 员工产量日底稿：工价进入维度，换价会拆行。
create table if not exists report_lab.employee_output_daily (
    id                    bigserial,
    biz_date              date           not null,
    production_group_id   bigint         not null default 0,
    production_group_name varchar(64)    not null default '',
    employee_id           bigint         not null default 0,
    employ_no             varchar(64)    not null default '',
    employee_name         varchar(64)    not null default '',
    produce_order_id      bigint         not null default 0,
    produce_order_code    varchar(64)    not null default '',
    process_version_id    bigint         not null default 0,
    process_no            varchar(32)    not null default '',
    process_info_id       bigint         not null default 0,
    process_code          varchar(32)    not null default '',
    process_name          varchar(64)    not null default '',
    color_name            varchar(32)    not null default '',
    size_name             varchar(32)    not null default '',
    work_price            numeric(12, 4) not null default 0,
    total                 int            not null default 0,
    report_count          int            not null default 0,
    base_amount           numeric(18, 6) not null default 0,
    adjust_amount         numeric(18, 6) not null default 0,
    final_amount          numeric(18, 6) not null default 0,
    closed_flag           boolean        not null default false,
    row_version           bigint         not null default 0,
    create_time           timestamptz    not null default now(),
    update_time           timestamptz    not null default now(),
    primary key (id, biz_date),
    unique (biz_date, production_group_id, employee_id, produce_order_id,
            process_version_id, process_no, color_name, size_name, work_price)
) partition by range (biz_date);

-- 数据集脏标记：消费者按生产单维度合并，驱动进度类重算。
create table if not exists report_lab.aggregation_dirty (
    dataset_code  varchar(64) not null,
    scope_key     varchar(64) not null,
    dirty_version bigint      not null default 1,
    status        int         not null default 0,
    update_time   timestamptz not null default now(),
    primary key (dataset_code, scope_key)
);

-- 消费水位：只前推，不回退。
create table if not exists report_lab.dataset_watermark (
    dataset_code           varchar(64) primary key,
    source_max_create_time timestamptz,
    refreshed_at           timestamptz not null default now()
);

-- 重算任务：消费者反查工序键失败的兜底待办。
create table if not exists report_lab.recompute_task (
    id              bigserial    primary key,
    biz_type        varchar(32)  not null,
    fact_id         bigint       not null default 0,
    process_info_id bigint       not null default 0,
    status          int          not null default 0,
    error_message   varchar(500),
    create_time     timestamptz  not null default now(),
    update_time     timestamptz  not null default now()
);

-- 种子数据：3 个员工、3 道工序（首道/末道标记）、一个演示生产单。
insert into report_lab.employee (id, employee_no, employee_name) values
    (101, 'YG001', '张三'),
    (102, 'YG002', '李四'),
    (103, 'YG003', '王五')
on conflict (id) do nothing;

insert into report_lab.process_info (id, process_id, process_no, process_name, first_process, complete_process) values
    (1001, 11, 'OP1', '车缝', true, false),
    (1002, 12, 'OP2', '锁边', false, false),
    (1003, 13, 'OP3', '整烫', false, true)
on conflict (id) do nothing;
