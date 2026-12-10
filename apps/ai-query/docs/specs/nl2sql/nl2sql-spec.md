# 自然语言取数规格

## 1. 文档信息

| 项 | 内容 |
|---|---|
| 版本 | v0.1 |
| 状态 | 草稿（M0 待评审） |
| 关联 PRD | `docs/specs/prd/20261210-nl2sql-demo.md` |
| 关联评测 | `docs/specs/eval/eval-spec.md` |
| 参考实现 | `platform-parent` 的 `DataQueryTool`、`AiSqlExecutor`、`AiSqlTablePolicy`、`TenantIsolationRewriter` |

## 2. 范围

本规格覆盖：

- 单轮/多轮取数流水线；
- HTTP 与 SSE 契约；
- SQL Guard 与只读执行器；
- Schema Linking 与语义层；
- 行级权限与审计；
- 配置项与错误码。

不覆盖：前端组件细节、MES 接入网络方案、具体 Prompt 全文。

## 3. 流水线

```text
1. 入口校验
   问题非空/长度、会话归属、数据源权限、用户 scope

2. 理解（Schema Linking）
   候选表/列/指标检索 → 相关表 Top 5–8 → 列裁剪 → JOIN 扩展
   输出：tables、columns、metrics、dimensions、timeRange、ambiguity

3. 生成
   第一次模型调用：Plan + 是否需要澄清
   第二次模型调用：SQL + assumptions + chart
   输出必须是结构化 JSON；解析失败转 MODEL_INVALID_OUTPUT

4. 静态校验（Guard）
   单条 SELECT/WITH、无写语义、对象白名单、列白名单、
   函数白名单、SQL 长度、禁止系统 schema

5. 计划预检
   EXPLAIN (FORMAT JSON)：预估行数/成本超限拒绝

6. 只读执行
   设置事务级 scope、statement_timeout、返回行数上限、
   取 max+1 判断截断、结束 rollback

7. 自纠错
   仅对 SQL_PARSE_FAILED / SQL_EXECUTION_FAILED / 未知列等可修复错误重试
   最多 2 次；安全拒绝、超时、权限不足不重试

8. 结果表达
   列 schema + 行数据 + truncated + 图表建议 + 一句话结论

9. 审计与落库
   会话/轮次/审计事件；SSE 推送 done 或 error
```

## 4. 接口

### 4.1 发起取数（SSE）

```text
POST /api/query/stream
Content-Type: application/json
Accept: text/event-stream
```

请求：

```json
{
  "sessionId": 123,
  "datasourceCode": "demo",
  "question": "昨天一厂的良率是多少？",
  "clarificationId": null,
  "options": {
    "maxRows": 200
  }
}
```

字段：

| 字段 | 类型 | 必填 | 规则 |
|---|---|---|---|
| sessionId | long | 否 | 为空新建会话 |
| datasourceCode | string | 是 | 当前用户有权限的数据源 |
| question | string | 是 | 1–500 字 |
| clarificationId | string | 否 | 回答上一轮澄清时携带 |
| options.maxRows | int | 否 | 只能调小，不能超过服务端上限 |

客户端不能传 `factoryId`、`role`、`scope`、`sql`。

### 4.2 非流式取数（评测/调试）

```text
POST /api/query/execute
```

请求同上，返回最终结构：

```json
{
  "turnId": 1001,
  "plan": {
    "tables": ["demo_mes.mes_production_record", "demo_mes.mes_factory"],
    "metrics": ["yield_rate"],
    "dimensions": ["factory"],
    "timeRange": {"start": "2026-12-09", "end": "2026-12-09"},
    "assumptions": ["昨天按业务时区 Asia/Shanghai 计算"]
  },
  "sql": "select ...",
  "columns": [{"name": "factory_name", "type": "text"}],
  "rows": [{"factory_name": "一厂", "yield_rate": 0.97}],
  "rowCount": 1,
  "truncated": false,
  "chart": {"type": "bar", "x": "factory_name", "y": ["yield_rate"]},
  "summary": "昨天一厂良率为 97.0%。",
  "auditId": 5001,
  "durationMs": 1234
}
```

该接口仅供管理端和评测使用，仍完整走 Guard 与只读执行器。

### 4.3 会话与轮次

```text
GET  /api/query/sessions
GET  /api/query/sessions/{sessionId}/turns
POST /api/query/turns/{turnId}/cancel
```

### 4.4 数据源与目录

```text
GET  /api/query/datasources                 列表（管理员）
POST /api/query/datasources                 新增/修改（密码只写不读）
POST /api/query/datasources/{id}/test       测试只读连接
POST /api/query/datasources/{id}/sync       同步目录
GET  /api/query/catalog?datasourceCode=demo 当前允许的表/列/指标
```

### 4.5 评测

```text
POST /api/query/eval/run
GET  /api/query/eval/runs/{runId}
```

## 5. SSE 事件契约

事件顺序：`session → plan → sql → guard → rows → summary → audit → done`。

| 事件 | 时机 | 主要字段 | 说明 |
|---|---|---|---|
| `session` | 会话建立后 | `sessionId,title,datasourceCode,schemaVersion` | 前端记录会话 |
| `plan` | 理解完成 | `tables,metrics,dimensions,timeRange,assumptions,confidence` | 展示“我理解成了什么” |
| `schema` | 可选调试 | `tables,columns` | 折叠展示，不默认下发 |
| `sql` | 生成完成 | `sql,sqlHash,rationale,attempt` | 展示 SQL |
| `guard` | 每道校验后 | `checks[],decision,rewrittenSql?` | 展示通过/拒绝 |
| `rows` | 执行完成 | `columns[],rows[],rowCount,truncated` | 空结果也必须发 |
| `chart` | 可选 | `type,x,y,series,title` | 仅建议，前端可忽略 |
| `summary` | 结论完成 | `content,caveats` | 必须基于实际结果 |
| `clarify` | 发现歧义 | `question,options[],clarificationId` | 本轮终止，等待用户 |
| `audit` | 审计写入后 | `turnId,auditId,durationMs` | 可展开 |
| `error` | 任意阶段失败 | `code,message,stage,retryable` | 终止事件，不再发 done |
| `done` | 成功结束 | `turnId,status` | 结束 loading |
| `ping` | 心跳 | `timestamp` | 前端忽略 |

约定：

- `error` 与 `clarify` 都是终止事件；
- `rows` 可能为空数组，用于区分“没有数据”和“还没返回”；
- 事件只加字段、不删字段；前端必须容忍未知事件；
- `session` 事件带 `schemaVersion`，方便前后端演进；
- 截断必须通过 `truncated=true` 明确暴露。

## 6. SQL Guard

### 6.1 校验顺序

```text
1. 长度 ≤ maxSqlLength
2. AST 解析成功
3. 语句数量 = 1
4. 语句类型 ∈ {SELECT, WITH}
5. 不含 SELECT INTO、FOR UPDATE/SHARE、事务控制、DDL/DML
6. 所有对象在允许 schema/表白名单内
7. 所有引用列在 `aq_column_meta` 白名单内（或已登记 *）
8. 函数在允许清单内
9. 不含系统 schema（pg_catalog、information_schema、pg_toast、pg_temp*）
10. 无参数占位符（SQL 由服务端生成，使用字面量或绑定参数）
```

任何一步失败都返回稳定错误码，**绝不降级为“原样执行”**。

### 6.2 默认配置

| 配置 | 默认 | 说明 |
|---|---|---|
| `aq.query.enabled` | true | 取数能力开关 |
| `aq.query.max-sql-length` | 20000 | SQL 字符上限 |
| `aq.query.max-return-rows` | 200 | 返回给前端/模型的行数 |
| `aq.query.max-scan-rows` | 2000 | 结果集拒绝阈值 |
| `aq.query.query-timeout-seconds` | 5 | `statement_timeout` |
| `aq.query.explain-precheck` | true | EXPLAIN 预检 |
| `aq.query.explain-fail-closed` | true | 预检失败直接拒绝（demo 用严格模式） |
| `aq.query.max-estimated-rows` | 500000 | 单节点预估行数 |
| `aq.query.max-estimated-cost` | 100000 | 计划总成本 |
| `aq.query.max-repair-attempts` | 2 | 自纠错次数 |

### 6.3 行级权限

- 服务端从 `aq_user_scope` 解析当前用户可见工厂；
- 每次查询事务内执行 `select set_config('app.factory_ids', ?, true)`；
- RLS 策略读取 `app.factory_ids`，默认无变量时拒绝全部行；
- 事务结束自动失效，不污染连接池；
- 应用层 scope 是第一道，RLS 是第二道；
- `EXPLAIN` 与实际执行必须在同一事务、同一 scope 下。

## 7. Schema Linking

### 7.1 输入

- 用户问题；
- 数据源允许的表/列元数据；
- 语义层指标、维度、同义词、JOIN 图；
- 固定参考日期与业务时区。

### 7.2 步骤

```text
1. 表级召回：关键词 + 同义词 + 表注释，取 Top 5–8
2. 列级裁剪：只保留相关列，附业务名、类型、同义词、枚举
3. JOIN 扩展：沿 `aq_join_hint` 补齐必要维度表，标注基数
4. 示例召回：按问题相似度取 2–3 条“问题 → SQL”示例
5. Token 预算：超限时优先删低分表、示例和长注释
```

演示库表少，可以全量；MES 必须走检索。M0 先用关键词 + 同义词 + 注释，不引入向量库。

## 8. 语义层

### 8.1 指标

指标是**可执行契约**，不是文档：

| 字段 | 说明 |
|---|---|
| code | 稳定编码，如 `yield_rate` |
| name | 中文名，如“良率” |
| synonyms | 同义词，如“合格率” |
| expression | SQL 表达式，如 `sum(good_qty) / nullif(sum(output_qty), 0)` |
| grain | 粒度：日/班次/工单 |
| default_time_column | 默认时间列 |
| unit | 百分比/件 |
| additive | 是否可加 |
| version | 口径版本，审计记录 |

规则：事实表存可加量，比率查询时计算；禁止对每日比率再求平均。

### 8.2 演示指标

| 指标 | 表达式 |
|---|---|
| 产量 `output_qty` | `sum(output_qty)` |
| 良品数 `good_qty` | `sum(good_qty)` |
| 次品数 `defect_qty` | `sum(defect_qty)` |
| 报废数 `scrap_qty` | `sum(scrap_qty)` |
| 良率 `yield_rate` | `sum(good_qty) / nullif(sum(output_qty), 0)` |
| 次品率 `defect_rate` | `sum(defect_qty) / nullif(sum(output_qty), 0)` |
| 报废率 `scrap_rate` | `sum(scrap_qty) / nullif(sum(output_qty), 0)` |

### 8.3 维度与 JOIN

- 维度：`production_date`、`factory`、`line`、`product`、`shift`；
- JOIN：`mes_production_record → mes_work_order → mes_factory/mes_line/mes_product`；
- JOIN 提示记录基数（一对多/多对一），防止扇出。

## 9. 自纠错与多轮

### 9.1 自纠错

| 错误 | 是否重试 |
|---|---|
| SQL 语法错 | 是 |
| 未知表/列 | 是，附相关表结构 |
| 类型不匹配 | 是 |
| 对象/列被白名单拒绝 | 否 |
| 超时/资源超限 | 否 |
| 权限不足 | 否 |
| 模型输出非法 JSON | 是，最多 1 次 |

规则：

- 最多 2 次；
- 每次尝试都记录 SQL 和错误；
- 第二次仍失败，返回结构化失败，不猜；
- 结果为空时先判断“确实没有数据”还是“条件写错”，必要时澄清。

### 9.2 多轮

- 请求只带 `sessionId` 和本轮问题；
- 服务端取最近 3 轮的 `question + plan + sql + summary`；
- 不把结果行原文放进模型上下文；
- 跟进类型：时间平移、维度下钻、过滤变化、指标替换、新话题；
- 新话题重新做 Schema Linking，不继承旧表；
- 澄清用 `clarificationId` 绑定，避免误判为新问题。

## 10. 审计

`aq_query_audit_event` 追加写，记录：

| 字段 | 说明 |
|---|---|
| turn_id | 轮次 |
| username | 查询人 |
| datasource_id | 数据源 |
| phase | input/link/plan/generate/guard/execute/summary |
| decision | allow/deny/retry/success/fail |
| detail_json | 阶段详情：检查项、错误码、scope、行数、耗时 |
| created_at | 时间 |

`aq_query_turn` 额外记录：

- `plan_json`、`sql_text`、`sql_hash`；
- `row_count`、`truncated`、`duration_ms`；
- `model_name`、`prompt_version`、`semantic_version`；
- `error_code`、`error_stage`。

默认不存全量结果行；审计不是数据湖。

## 11. 错误码

| 错误码 | 阶段 | 含义 | 可重试 |
|---|---|---|---|
| `AUTH_REQUIRED` | 入口 | 未登录/过期 | 否 |
| `INVALID_QUESTION` | 入口 | 问题为空/过长 | 否 |
| `DATASOURCE_NOT_FOUND` | 入口 | 数据源不存在/停用 | 否 |
| `DATASOURCE_UNAVAILABLE` | 连接 | 连不上/只读校验失败 | 是 |
| `SCHEMA_LINK_EMPTY` | 理解 | 找不到相关表 | 否，建议澄清 |
| `PLAN_INVALID` | 理解 | Plan 与语义层不一致 | 否 |
| `CLARIFICATION_REQUIRED` | 理解 | 需要用户澄清 | 否 |
| `SQL_GEN_FAILED` | 生成 | 模型未返回合法结构 | 是，有限次 |
| `SQL_PARSE_FAILED` | Guard | AST 解析失败 | 是，有限次 |
| `SQL_MULTI_STATEMENT` | Guard | 多语句 | 否 |
| `SQL_FORBIDDEN_STATEMENT` | Guard | 非 SELECT/含锁/含写入 | 否 |
| `SQL_TABLE_DENIED` | Guard | 表不在白名单 | 否 |
| `SQL_COLUMN_DENIED` | Guard | 列不在白名单/敏感列 | 否 |
| `SQL_TOO_LONG` | Guard | 超过长度上限 | 否 |
| `SQL_SCAN_LIMIT` | 预检 | EXPLAIN 预估行数/成本超限 | 否 |
| `SQL_TIMEOUT` | 执行 | 超过 statement_timeout | 否 |
| `SQL_EXECUTION_FAILED` | 执行 | 数据库报错 | 视情况 |
| `RESULT_TOO_LARGE` | 执行 | 结果集超过拒绝阈值 | 否 |
| `RESULT_TRUNCATED` | 执行 | 结果被截断（警告） | — |
| `ANSWER_UNFAITHFUL` | 总结 | 总结与结果不一致 | 否 |
| `MODEL_ERROR` | 生成 | 模型超时/限流/空返回 | 是 |
| `CANCELLED` | 任意 | 用户取消 | 否 |

模型只拿到脱敏后的错误码与可读原因，不暴露堆栈、连接串或凭据。

## 12. 数据模型

表结构见 `src/main/resources/db/ai-query.sql`。关键约定：

- `aq_datasource.secret_ref` 存环境变量名或密钥系统 key，不存明文密码；
- `aq_table_meta` / `aq_column_meta` 由目录同步维护，可人工补充业务名与同义词；
- `aq_metric.version` 与 `aq_query_turn.semantic_version` 对应；
- `aq_query_audit_event` 只追加；
- `aq_user_scope` 每次请求实时读取。

## 13. 验收映射

| PRD 验收 | 规格落点 |
|---|---|
| 单轮取数 | §3、§4、§5 |
| 安全拒绝 | §6、§11 |
| 行级权限 | §6.3、`rls-demo.sql` |
| 可解释 | §5 `plan`/`sql`/`guard` 事件 |
| 可复盘 | §10 |
| 可评测 | §4.2、`eval-spec.md` |
