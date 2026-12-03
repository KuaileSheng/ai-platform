# 报表缓存实验台（report-lab）

用最小系统复刻生产环境的「报工事实 → outbox 事件 → 增量消费者 → 日聚合底稿 → 分区维护 → 回填对账」链路，用来动手理解每个环节在做什么。

- 入口页面：<http://localhost:8080/report-lab.html>
- 接口前缀：`/lab/**`（不经过登录拦截器，方便 curl 演练）
- 代码包：`com.learn.ai.reportlab`
- 数据库 schema：`report_lab`（与 ai-learn 原有表隔离）

## 1. 链路总览

```
POST /lab/reporting
  └─ TransactionTemplate
       ├─ insert report_lab.reporting_work
       └─ insert report_lab.fact_change_event(delta_json)

ReportDeltaConsumerLab  @Scheduled(2s，可配置)
  └─ 单事务 consumeOnce()
       ├─ select ... for update skip locked，limit batch
       ├─ 逐条 applyEvent
       │    ├─ 解析 delta_json（维度 + 有符号度量）
       │    ├─ 工序键缺失 → 反查 process_info；仍失败写 recompute_task
       │    └─ upsert production_output_daily / employee_output_daily
       ├─ 删除已消费事件（带 create_time，触发分区裁剪）
       └─ 推进 dataset_watermark

PartitionJobLab  启动 + 定时
  └─ ensure_day_partition / ensure_month_partition
```

## 2. 表结构

| 表 | 说明 |
|---|---|
| `report_lab.reporting_work` | 报工事实（OLTP，一次报工一行） |
| `report_lab.fact_change_event` | outbox，按 `create_time` 天分区，`delta_json` 存有符号增量 |
| `report_lab.production_output_daily` | 生产日聚合，按 `biz_date` 月分区，维度不含员工 |
| `report_lab.employee_output_daily` | 员工产量日底稿，按 `biz_date` 月分区，工价进唯一键 |
| `report_lab.aggregation_dirty` | 数据集脏标记（生产单维度，dirty_version 累加） |
| `report_lab.dataset_watermark` | 消费水位（只前推） |
| `report_lab.recompute_task` | 工序键反查失败的重算待办 |
| `report_lab.employee` / `process_info` | 演示用主数据 |

关键约束：分区表主键必须包含分区键；聚合表唯一键 = 业务维度；`ON CONFLICT ... DO UPDATE` 用累加语义。

## 3. 主要接口

| 方法 | 路径 | 作用 |
|---|---|---|
| GET | `/lab/status` | 消费者状态 + 积压/水位/脏标记 |
| GET | `/lab/options` | 员工、工序下拉数据 |
| POST | `/lab/reporting` | 新增报工（写事实 + outbox） |
| POST | `/lab/reporting/{id}/total?total=&date=` | 修改数量（旧值负增量 + 新值正增量） |
| POST | `/lab/reporting/{id}/delete` | 删除（负增量 + 物理删除） |
| GET | `/lab/reporting?orderId=` | 查看报工事实 |
| GET | `/lab/events?limit=` | 查看 outbox 事件 |
| GET | `/lab/lag` | 未消费事件数、水位、脏标记 |
| POST | `/lab/consumer/run?batch=` | 手动消费一轮 |
| POST | `/lab/consumer/enabled?enabled=` | 运行期启停消费者 |
| GET | `/lab/aggregate?orderId=` | 查看两张日聚合 |
| GET | `/lab/compare?orderId=` | 事实与聚合对账 |
| GET | `/lab/partitions` | 分区清单 |
| POST | `/lab/partitions/ensure?days=&months=` | 手动补分区 |
| POST | `/lab/backfill?from=&to=` | 覆盖式历史回填 |
| GET | `/lab/recompute/tasks` | 重算任务列表 |
| POST | `/lab/recompute/run` | 执行可自动修复的任务 |
| POST | `/lab/recompute/fix?taskId=&processInfoId=` | 人工指定工序修复 |

## 4. 实验步骤（curl）

先启动应用：`mvn spring-boot:run`（或 `java -jar target/ai-learn-0.0.1-SNAPSHOT.jar`），页面与接口均无需登录。

### 实验 1：一条报工如何变成事件与聚合

```bash
curl -s -X POST localhost:8080/lab/reporting -H 'Content-Type: application/json' -d '{
  "employeeId":101,"groupId":1,"groupName":"一线","sectionId":2,"sectionName":"缝制",
  "orderId":900001,"orderCode":"PO-666","processVersionId":900,"processNo":"",
  "processInfoId":1001,"colorName":"橙色","sizeName":"M",
  "workPrice":1.2,"total":3,"reportingDate":"2026-11-18"}'

curl -s localhost:8080/lab/events?limit=5      # 看到 INSERT 事件，delta.total = +3
curl -s 'localhost:8080/lab/compare?orderId=900001'   # consistent=true
```

### 实验 2：暂停消费者，观察积压

```bash
curl -s -X POST 'localhost:8080/lab/consumer/enabled?enabled=false'
curl -s -X POST localhost:8080/lab/reporting -H 'Content-Type: application/json' -d '{...}'  # 再报一条
curl -s localhost:8080/lab/lag                 # pendingEvents 增加，聚合不变
curl -s -X POST 'localhost:8080/lab/consumer/enabled?enabled=true'
curl -s -X POST localhost:8080/lab/consumer/run   # 手动消费后聚合追上
```

### 实验 3：修改与删除 = 有符号增量

```bash
curl -s -X POST 'localhost:8080/lab/reporting/1/total?total=5'
curl -s 'localhost:8080/lab/events?limit=5'    # 两条 UPDATE：-3 与 +5
curl -s -X POST localhost:8080/lab/reporting/1/delete
curl -s 'localhost:8080/lab/aggregate?orderId=900001'   # 归零后聚合行被删掉
```

### 实验 4：工序键缺失 → 重算任务

新增时把 `processInfoId` 传 0：

```bash
curl -s localhost:8080/lab/recompute/tasks     # 出现 PROCESS_REKEY 待办
curl -s -X POST 'localhost:8080/lab/recompute/fix?taskId=1&processInfoId=1001'
```

### 实验 5：分区

```bash
curl -s localhost:8080/lab/partitions
curl -s -X POST 'localhost:8080/lab/partitions/ensure?days=3&months=2'
```

对应 SQL：

```sql
select child.relname, parent.relname from pg_inherits i
  join pg_class child on child.oid = i.inhrelid
  join pg_class parent on parent.oid = i.inhparent
 where child.relnamespace = 'report_lab'::regnamespace;
```

### 实验 6：历史回填

```bash
curl -s -X POST 'localhost:8080/lab/backfill?from=2026-11-01&to=2026-11-30'
curl -s 'localhost:8080/lab/compare?orderId=900001'   # 差异归零
```

### 实验 7：并发消费（单进程双 worker）

页面「8. 并发消费实验」或 curl：

```bash
# 暂停自动消费，避免和实验 worker 抢事件
curl -s -X POST 'localhost:8080/lab/consumer/enabled?enabled=false'
# 造 200 条报工与事件
curl -s -X POST 'localhost:8080/lab/reporting/batch?count=200&orderId=900001&orderCode=PO-666'
# 两个 worker 并发抢事件
curl -s -X POST 'localhost:8080/lab/consumer/race?workers=2&batch=20&skipLocked=true&slowMs=0&pauseAuto=true'
curl -s 'localhost:8080/lab/compare?orderId=900001'
# 恢复自动消费
curl -s -X POST 'localhost:8080/lab/consumer/enabled?enabled=true'
```

返回示例：

```json
{"workers":2,"batchSize":20,"skipLocked":true,"slowMs":5,"elapsedMs":6111,
 "perWorkerConsumed":[60,60],"totalConsumed":120,"distinctConsumed":120,
 "duplicates":0,"retries":5}
```

判断标准：

- `perWorkerConsumed` 两个值都不为 0 → 确实分流了；
- `totalConsumed == distinctConsumed`、`duplicates == 0` → 没有重复消费；
- 随后 `compare` 三方一致 → 没有丢事件。

对比实验：把 `skipLocked=false` 再跑一次。第二个 worker 会被 `for update` 行锁阻塞，
事件被串行处理；在本地小数据量下它反而可能更快，因为没有并发死锁重试。

**关于 `retries`**：多个 worker 同时更新相同的聚合行/脏标记时，PostgreSQL 可能判定死锁并
回滚其中一个事务。实验台的 worker 会对整批做有限重试（最多 3 次、退避 20/40/60ms），
因为「事件累加成功后才删除」，整批回滚重试是安全的。生产实现同样需要这类重试或按作用域
串行化；`aggregation_dirty` 的并发插入则用事务级 advisory lock 串行化。

### 实验 8：真双实例（部署形态）

同一数据库启动两个进程：

```bash
java -jar target/ai-learn-0.0.1-SNAPSHOT.jar --server.port=8080
java -jar target/ai-learn-0.0.1-SNAPSHOT.jar --server.port=8081
```

两边定时消费者都开着，在 8080 造事件：

```bash
curl -s -X POST 'localhost:8080/lab/reporting/batch?count=500'
curl -s localhost:8080/lab/lag        # 观察积压下降
curl -s 'localhost:8080/lab/compare?orderId=900001'
```

观察两份日志都有「报表增量消费完成，events=N」，合计等于事件总数，对账无差异。

### 实验 9：重复投递反例（聚合不幂等）

```bash
curl -s -X POST localhost:8080/lab/events/duplicate     # 复制一条事件
curl -s -X POST localhost:8080/lab/consumer/run         # 消费掉
curl -s 'localhost:8080/lab/compare?orderId=900001'     # productionDiff > 0
```

结论：增量聚合是「加法语义」，本身不幂等。正确性来自 **事件只被消费一次**——
消费和删除在同一个事务里完成；如果事件被重复写入 outbox，聚合就会重复累加。

## 5. 可调配置

`application.yml`：

```yaml
report-lab:
  consumer:
    enabled: true          # 启动时是否自动消费
    fixed-delay-ms: 2000   # 调度间隔
    batch-size: 100        # 每批事件数
    window-days: 7         # 只消费最近 N 天事件（演示窗口）
  partition:
    day-ahead: 1           # 启动时预建几天 outbox 分区
    month-ahead: 1         # 启动时预建几个月聚合分区
```

环境变量：`REPORT_LAB_CONSUMER_ENABLED`、`REPORT_LAB_CONSUMER_DELAY_MS`、`REPORT_LAB_CONSUMER_BATCH`、`REPORT_LAB_CONSUMER_WINDOW_DAYS`。

## 6. 文件地图

| 文件 | 职责 |
|---|---|
| `resources/report-lab.sql` | schema、分区函数、建表、种子数据（幂等） |
| `reportlab/model/ReportDelta.java` | 维度 + 有符号度量 |
| `reportlab/service/ReportDeltaFactory.java` | 事实 → 增量（纯函数，有单测） |
| `reportlab/service/ReportingWorkService.java` | 写事实 + 写事件（同一事务） |
| `reportlab/service/ReportDeltaConsumerLab.java` | 抢事件、累加、删事件、推水位 |
| `reportlab/service/PartitionService.java` + `job/PartitionJobLab.java` | 分区校验与维护 |
| `reportlab/service/RecomputeService.java` | 工序键缺失的兜底重算 |
| `reportlab/service/BackfillService.java` | 覆盖式回填 |
| `reportlab/service/ReportQueryService.java` | 事件、积压、聚合、对账查询 |
| `reportlab/ReportLabController.java` | `/lab/**` 接口 |
| `static/report-lab.html` | 演示页面 |

## 7. 与生产实现的差异（刻意简化）

1. 没有租户维度、逻辑删除、审计字段。
2. 只处理 `REPORTING_WORK` 一种事实；质检/裁剪事件在生产里走脏标记 + 重算。
3. 回填采用「区间删除 + 汇总插入」，生产环境通常按作用域异步重算。
4. 没有定时对账任务；对账接口只做即时比对，供实验使用。
5. `work_day_flag` 固定为 true（生产实现当前也如此，验厂模式尚未落字段）。

## 8. 已知风险（与生产一致的部分）

- 消费者停机超过 `window-days` 会丢事件，只能靠回填/重算兜底。
- 聚合是最终一致：页面数字会滞后一个调度周期 + 查询缓存（本实验无缓存）。
- `employee_output_daily` 把工价放进唯一键，换价会拆行，统计要 `SUM`。
- 回填与消费者并发会产生覆盖竞争，演示时请先暂停消费者。
