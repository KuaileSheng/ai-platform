-- 自然语言取数 Demo · 演示 MES 库
-- 说明：
--   1. 仅用于本地演示与评测；每次启动清空并重建数据，schema 与表级授权保留；
--   2. 数据围绕固定参考日期 2026-12-09 生成，不使用 now()，保证评测可复现；
--   3. 事实表只存可加量（产出、良品、次品、报废），比率由语义层在查询时计算；
--   4. 表/字段注释是 Schema Linking 的输入，不要省略。

create schema if not exists demo_mes;

-- ---------------------------------------------------------------------------
-- 维度表
-- ---------------------------------------------------------------------------

create table if not exists demo_mes.mes_factory (
    id      serial primary key,
    code    varchar(20) not null unique,
    name    varchar(50) not null,
    region  varchar(50) not null
);
comment on table demo_mes.mes_factory is '工厂维度表';
comment on column demo_mes.mes_factory.code is '工厂编码，如 F1';
comment on column demo_mes.mes_factory.name is '工厂名称，如 一厂';
comment on column demo_mes.mes_factory.region is '工厂所在地区';

create table if not exists demo_mes.mes_line (
    id          serial primary key,
    factory_id  integer not null references demo_mes.mes_factory (id),
    code        varchar(30) not null unique,
    name        varchar(50) not null
);
comment on table demo_mes.mes_line is '产线维度表';
comment on column demo_mes.mes_line.factory_id is '所属工厂';
comment on column demo_mes.mes_line.code is '产线编码，如 F1-L1';
comment on column demo_mes.mes_line.name is '产线名称，如 一厂一线';

create table if not exists demo_mes.mes_product (
    id        serial primary key,
    code      varchar(30) not null unique,
    name      varchar(80) not null,
    category  varchar(50) not null
);
comment on table demo_mes.mes_product is '产品维度表';
comment on column demo_mes.mes_product.code is '产品编码，如 P100';
comment on column demo_mes.mes_product.name is '产品名称';
comment on column demo_mes.mes_product.category is '产品品类';

-- ---------------------------------------------------------------------------
-- 工单与生产事实
-- ---------------------------------------------------------------------------

create table if not exists demo_mes.mes_work_order (
    id             serial primary key,
    order_no       varchar(30) not null unique,
    factory_id     integer not null references demo_mes.mes_factory (id),
    line_id        integer not null references demo_mes.mes_line (id),
    product_id     integer not null references demo_mes.mes_product (id),
    plan_qty       integer not null,
    planned_start  date not null,
    planned_end    date not null,
    status         varchar(20) not null check (status in ('PLANNED', 'IN_PROGRESS', 'CLOSED'))
);
comment on table demo_mes.mes_work_order is '生产工单表';
comment on column demo_mes.mes_work_order.order_no is '工单号';
comment on column demo_mes.mes_work_order.factory_id is '所属工厂';
comment on column demo_mes.mes_work_order.line_id is '生产产线';
comment on column demo_mes.mes_work_order.product_id is '生产产品';
comment on column demo_mes.mes_work_order.plan_qty is '计划数量';
comment on column demo_mes.mes_work_order.planned_start is '计划开始日期';
comment on column demo_mes.mes_work_order.planned_end is '计划结束日期';
comment on column demo_mes.mes_work_order.status is '工单状态：PLANNED 计划中，IN_PROGRESS 在产，CLOSED 已关闭';

create table if not exists demo_mes.mes_production_record (
    id               bigserial primary key,
    work_order_id    integer not null references demo_mes.mes_work_order (id),
    factory_id       integer not null references demo_mes.mes_factory (id),
    line_id          integer not null references demo_mes.mes_line (id),
    product_id       integer not null references demo_mes.mes_product (id),
    production_date  date not null,
    shift            varchar(10) not null check (shift in ('DAY', 'NIGHT')),
    output_qty       integer not null check (output_qty >= 0),
    good_qty         integer not null check (good_qty >= 0),
    defect_qty       integer not null check (defect_qty >= 0),
    scrap_qty        integer not null check (scrap_qty >= 0),
    constraint ck_production_qty check (good_qty + defect_qty = output_qty)
);
comment on table demo_mes.mes_production_record is '每日每班次生产记录事实表';
comment on column demo_mes.mes_production_record.work_order_id is '所属工单';
comment on column demo_mes.mes_production_record.factory_id is '工厂，用于行级权限';
comment on column demo_mes.mes_production_record.line_id is '产线';
comment on column demo_mes.mes_production_record.product_id is '产品';
comment on column demo_mes.mes_production_record.production_date is '业务生产日期，不是入库时间';
comment on column demo_mes.mes_production_record.shift is '班次：DAY 白班，NIGHT 夜班';
comment on column demo_mes.mes_production_record.output_qty is '产出数量，等于良品数加次品数';
comment on column demo_mes.mes_production_record.good_qty is '良品数量';
comment on column demo_mes.mes_production_record.defect_qty is '次品数量';
comment on column demo_mes.mes_production_record.scrap_qty is '报废数量，不计入产出';

create table if not exists demo_mes.mes_defect (
    id           bigserial primary key,
    record_id    bigint not null references demo_mes.mes_production_record (id),
    factory_id   integer not null references demo_mes.mes_factory (id),
    defect_code  varchar(20) not null,
    defect_qty   integer not null check (defect_qty >= 0)
);
comment on table demo_mes.mes_defect is '次品明细表';
comment on column demo_mes.mes_defect.record_id is '对应生产记录';
comment on column demo_mes.mes_defect.factory_id is '工厂，用于行级权限';
comment on column demo_mes.mes_defect.defect_code is '次品原因编码';
comment on column demo_mes.mes_defect.defect_qty is '次品数量';

create table if not exists demo_mes.mes_equipment_downtime (
    id          bigserial primary key,
    factory_id  integer not null references demo_mes.mes_factory (id),
    line_id     integer not null references demo_mes.mes_line (id),
    start_time  timestamptz not null,
    end_time    timestamptz not null,
    reason      varchar(100) not null
);
comment on table demo_mes.mes_equipment_downtime is '设备停机记录表';
comment on column demo_mes.mes_equipment_downtime.factory_id is '工厂，用于行级权限';
comment on column demo_mes.mes_equipment_downtime.line_id is '产线';
comment on column demo_mes.mes_equipment_downtime.start_time is '停机开始时间';
comment on column demo_mes.mes_equipment_downtime.end_time is '停机结束时间';
comment on column demo_mes.mes_equipment_downtime.reason is '停机原因';

create index if not exists idx_production_date on demo_mes.mes_production_record (production_date);
create index if not exists idx_production_factory on demo_mes.mes_production_record (factory_id, production_date);
create index if not exists idx_production_line on demo_mes.mes_production_record (line_id, production_date);
create index if not exists idx_production_work_order on demo_mes.mes_production_record (work_order_id);
create index if not exists idx_defect_record on demo_mes.mes_defect (record_id);
create index if not exists idx_downtime_line on demo_mes.mes_equipment_downtime (line_id, start_time);

-- 每次启动清空数据但保留 schema 与表级授权，避免 RLS 只读角色每次都要重新 grant。
truncate table
    demo_mes.mes_defect,
    demo_mes.mes_equipment_downtime,
    demo_mes.mes_production_record,
    demo_mes.mes_work_order,
    demo_mes.mes_line,
    demo_mes.mes_product,
    demo_mes.mes_factory
    restart identity cascade;

-- ---------------------------------------------------------------------------
-- 种子维度
-- ---------------------------------------------------------------------------

insert into demo_mes.mes_factory (id, code, name, region) values
    (1, 'F1', '一厂', '杭州'),
    (2, 'F2', '二厂', '苏州'),
    (3, 'F3', '三厂', '越南');

insert into demo_mes.mes_line (id, factory_id, code, name) values
    (1, 1, 'F1-L1', '一厂一线'),
    (2, 1, 'F1-L2', '一厂二线'),
    (3, 2, 'F2-L1', '二厂一线'),
    (4, 2, 'F2-L2', '二厂二线'),
    (5, 3, 'F3-L1', '三厂一线');

insert into demo_mes.mes_product (id, code, name, category) values
    (1, 'P100', '基础款T恤', '上衣'),
    (2, 'P200', '运动长裤', '裤装'),
    (3, 'P300', '童装外套', '外套');

-- ---------------------------------------------------------------------------
-- 种子工单
-- ---------------------------------------------------------------------------

insert into demo_mes.mes_work_order
    (id, order_no, factory_id, line_id, product_id, plan_qty, planned_start, planned_end, status)
values
    (1, 'WO-2026-1101', 1, 1, 1, 12000, '2026-11-01', '2026-11-30', 'CLOSED'),
    (2, 'WO-2026-1102', 1, 2, 2, 15000, '2026-11-15', '2026-12-09', 'IN_PROGRESS'),
    (3, 'WO-2026-1103', 2, 3, 1, 10000, '2026-11-01', '2026-11-30', 'CLOSED'),
    (4, 'WO-2026-1104', 2, 4, 3, 9000, '2026-11-20', '2026-12-09', 'IN_PROGRESS'),
    (5, 'WO-2026-1105', 3, 5, 2, 18000, '2026-11-01', '2026-12-09', 'IN_PROGRESS'),
    (6, 'WO-2026-1201', 1, 1, 3, 4000, '2026-12-01', '2026-12-09', 'IN_PROGRESS'),
    (7, 'WO-2026-1202', 2, 3, 2, 5000, '2026-12-01', '2026-12-09', 'IN_PROGRESS'),
    (8, 'WO-2026-1203', 3, 5, 1, 6000, '2026-11-15', '2026-11-30', 'CLOSED');

-- ---------------------------------------------------------------------------
-- 生成生产记录：每个工单在计划区间内，每天白班/夜班各一条
-- 产出用日期与工单号做确定性变化，避免随机数导致评测漂移
-- ---------------------------------------------------------------------------

insert into demo_mes.mes_production_record
    (work_order_id, factory_id, line_id, product_id, production_date, shift,
     output_qty, good_qty, defect_qty, scrap_qty)
select
    w.id,
    w.factory_id,
    w.line_id,
    w.product_id,
    d::date,
    s.shift,
    base.qty,
    base.qty - base.defect,
    base.defect,
    base.scrap
from demo_mes.mes_work_order w
cross join lateral generate_series(w.planned_start, w.planned_end, interval '1 day') as d
cross join (values ('DAY', 5), ('NIGHT', -5)) as s(shift, shift_delta)
cross join lateral (
    select
        greatest(
            40,
            80
            + (w.id * 7) % 30
            + (extract(day from d)::int % 5) * 6
            + s.shift_delta
            - case when w.product_id = 3 then 25 else 0 end
        ) as qty,
        2 + (extract(doy from d)::int + w.id * 3) % 5 as defect,
        (extract(doy from d)::int + w.id) % 3 as scrap
) as base;

insert into demo_mes.mes_defect (record_id, factory_id, defect_code, defect_qty)
select
    r.id,
    r.factory_id,
    case when (r.id % 3) = 0 then 'D02' else 'D01' end,
    r.defect_qty
from demo_mes.mes_production_record r
where r.defect_qty > 0;

-- ---------------------------------------------------------------------------
-- 少量停机记录，供后续诊断类问题使用
-- ---------------------------------------------------------------------------

insert into demo_mes.mes_equipment_downtime (factory_id, line_id, start_time, end_time, reason) values
    (1, 1, '2026-12-08 09:00:00+08', '2026-12-08 10:30:00+08', '更换针板'),
    (1, 2, '2026-12-09 14:00:00+08', '2026-12-09 15:00:00+08', '面料断料'),
    (2, 3, '2026-12-07 08:30:00+08', '2026-12-07 09:10:00+08', '设备保养'),
    (2, 4, '2026-12-09 10:00:00+08', '2026-12-09 11:20:00+08', '张力异常'),
    (3, 5, '2026-12-06 13:00:00+08', '2026-12-06 14:00:00+08', '停电');

-- 显式 id 的维度/工单种子需要推进序列，避免后续无 id 插入主键冲突。
select setval(pg_get_serial_sequence('demo_mes.mes_factory', 'id'),
              coalesce((select max(id) from demo_mes.mes_factory), 1));
select setval(pg_get_serial_sequence('demo_mes.mes_line', 'id'),
              coalesce((select max(id) from demo_mes.mes_line), 1));
select setval(pg_get_serial_sequence('demo_mes.mes_product', 'id'),
              coalesce((select max(id) from demo_mes.mes_product), 1));
select setval(pg_get_serial_sequence('demo_mes.mes_work_order', 'id'),
              coalesce((select max(id) from demo_mes.mes_work_order), 1));
