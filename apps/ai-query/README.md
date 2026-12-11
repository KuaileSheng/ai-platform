# ai-query · 自然语言取数 Demo

这是 AI Platform 的第二个业务垂直切片，用来学习并演示 **NL2SQL（自然语言取数）** 的完整设计。

## 一句话设计观

> 把 NL2SQL 当成“受约束的查询编译器”，而不是“会写 SQL 的聊天机器人”。

模型只负责把自然语言翻译成 SQL；能不能执行、能看哪些数据、最多跑多久、出了问题怎么复盘，全部由确定性的代码和数据库保证。

## 当前状态

**M7：评测运行器已完成。** 还没有 MES 真实库接入和权限体验收敛。

M1 已实现：

- `apps/ai-query` Maven 模块，已注册到根 `pom.xml`；
- 固定演示账号 + 内存 token + `AiCurrentUserProvider` 适配；
- 元数据库与查询库分离，查询库使用独立只读连接池；
- `SqlGuard`：AST 单语句、SELECT-only、schema/表白名单、函数白名单、拒绝系统 schema/FOR UPDATE/SELECT INTO；
- `ReadOnlyQueryExecutor`：只读事务、`statement_timeout`、返回行数截断、结果集拒绝阈值、重复列拒绝；
- 事务级 `app.factory_ids` + PostgreSQL RLS 行级权限；
- `aq_query_session` / `aq_query_turn` / `aq_query_audit_event` 审计；
- 接口：`POST /api/query/execute`（管理员调试）、`POST /api/query/validate`（管理员调试）、`GET /api/query/datasources`。

M2 新增：

- `CatalogService`：从查询库 `pg_catalog` 同步表/列注释到 `aq_table_meta` / `aq_column_meta`，保留人工维护的业务名与同义词；
- 语义层：指标、同义词、维度、JOIN 图，指标带 `base_table` 和 `version`；
- `SchemaLinker`：指标/维度精确命中 + 表/列注释词元重叠 + JOIN 图扩展，输出候选表、列、指标、维度和歧义提示；
- 接口：`POST /api/query/catalog/sync`（管理员）、`GET /api/query/catalog`（管理员）、`POST /api/query/link`（登录用户）。

M3 新增：

- `PromptBuilder`：把 Schema Linking 结果组装成 Prompt，规则文本在 `resources/prompts/`；
- `LlmClient`：复用框架 `ProviderService` / `ChatModelFactory`，非流式调用 OpenAI 兼容或 Anthropic；
- `SqlResponseParser`：解析 Markdown 包裹的 JSON，处理澄清与非法输出；
- `Nl2SqlService`：链接 → 生成 → 护栏 → 只读执行 → 有限自纠错 → 审计；
- 自纠错：语法/未知列/执行错误最多重试 `max-repair-attempts` 次；安全拒绝、超时、白名单拒绝不重试；
- 接口：`POST /api/query/ask`（登录用户）。

M4 新增：

- `POST /api/query/stream`：SSE 事件 `session → plan → sql → guard → rows → chart → summary → audit → done`，失败发 `error`，歧义发 `clarify`；
- `apps/ai-query/frontend`：Vue 3 + Ant Design Vue 取数页，展示 Plan、SQL、护栏、结果表格、结论和审计；
- 框架前端 `@ai-platform/request` 新增通用 `stream(path, payload, onEvent)`，`streamChat` 保持兼容；
- Vite 代理默认指向 `http://127.0.0.1:8081`。

M5 新增：

- `sessionId` 贯穿请求、审计、SSE 和前端；同一会话的多轮追问会带上一轮问题/SQL/表；
- 澄清回答也能接上上一轮：`CLARIFICATION` 轮次会作为上下文，不会被当成新问题；
- 上一轮涉及的表合并进本轮 Schema Linking，支持“按产线拆开”“只看一厂”等追问；
- 前端新增 ECharts 图表组件，按模型返回的 `chart {type,x,y}` 渲染柱状图/折线图/饼图；
- 前端支持“新会话”、会话 id 展示。

M7 新增：

- `EvalRunner`：加载 `src/main/resources/eval/cases-verified.jsonl`，调用同一个取数链路，按结果集比对；
- 结果集比对：列名/位置映射、行多重集、数值容差、截断检测；
- 失败分类：`L1_SCHEMA_LINK`、`L2_METRIC`、`L3_SYNTAX`、`L4_JOIN`、`L5_TIME`、`L7_ORDER_LIMIT`、`L9_EXECUTION`、`L11_CLARIFY`、`L12_SECURITY` 等；
- 运行记录写入 `aq_eval_run` / `aq_eval_result`；
- 接口：`POST /api/query/eval/run`、`GET /api/query/eval/runs/{id}`（管理员）。

运行步骤见 `docs/specs/ops/runbook.md`。

M0 的产物（仍然有效）：

| 产物 | 路径 | 作用 |
|---|---|---|
| PRD | `docs/specs/prd/20261210-nl2sql-demo.md` | 失败模式、不变量、范围、权限、验收 |
| 取数规格 | `docs/specs/nl2sql/nl2sql-spec.md` | 流水线、SSE、错误码、护栏、语义层、审计 |
| 评测规格 | `docs/specs/eval/eval-spec.md` | 评测集格式、比对规则、失败分类 |
| 评测用例草稿 | `docs/specs/eval/cases.jsonl` | 16 条初始用例（待 M7 填金标准结果） |
| 演示数据库 | `src/main/resources/db/demo-mes.sql` | MES 风格固定快照数据 |
| 业务表 | `src/main/resources/db/ai-query.sql` | `aq_*` 元数据、语义、会话、审计、评测 |
| 行级权限 | `src/main/resources/db/rls-demo.sql` | PostgreSQL RLS 与演示 scope |

## 阅读顺序

1. 先读 PRD 的「失败模式与不变量」——这是整个设计的起点；
2. 再读取数规格的「流水线」和「护栏」——看每条不变量落在哪一层；
3. 然后看评测规格——理解“怎么判断设计有没有变好”；
4. 最后看 SQL 文件和 `platform-parent` 参考实现。

## 快速开始

```bash
# 1. 建库与只读角色（见 runbook）
createdb ai_query
psql -d ai_query -c "create role ai_query_ro login password 'change-me' nosuperuser nocreatedb nocreaterole noinherit;"

# 2. 启动（JDK 25）
mvn -f pom.xml -pl apps/ai-query -am -DskipTests package
java -jar apps/ai-query/target/ai-query-0.0.1-SNAPSHOT.jar

# 3. 首次启动后授权一次
psql -d ai_query -c "grant usage on schema demo_mes to ai_query_ro;"
psql -d ai_query -c "grant select on all tables in schema demo_mes to ai_query_ro;"

# 4. 管理员同步一次目录
curl -X POST http://localhost:8081/api/query/catalog/sync \
  -H "X-Auth-Token: <admin-token>" -H 'Content-Type: application/json' \
  -d '{"datasourceCode":"demo"}'

# 5. 启动取数前端（另开终端）
cd apps/ai-query/frontend
pnpm install
pnpm dev
# 打开 http://localhost:5176
```

环境变量与冒烟测试见 `docs/specs/ops/runbook.md`。

## 学习路线

- M0：文档与演示数据（已完成）
- M1：骨架、登录、数据源、手写 SQL 执行器（已完成）
- M2：Catalog、语义层、Schema Linking（当前）
- M3：LLM 单轮生成 + Guard + 执行
- M4：SSE 与前端
- M5：行级权限与审计加固
- M6：多轮、澄清、自纠错
- M7：评测与回归
- M8：接入 MES 只读库

完整计划见 `C:\Users\EDY\.claude\plans\snuggly-booping-starfish.md`（本地计划文件，不入库）。

## M0 验证记录

- 三个 SQL 脚本已在 PostgreSQL 18.6 临时库中执行通过；
- 演示数据：356 条生产记录、356 条次品明细、8 张工单、7 个指标；
- RLS 已验证：未设置 scope 返回 0 行；`app.factory_ids='1'` 只返回 F1；`'2'` 查询 F1 返回 0；
- 每次启动清空数据但保留 schema 与授权，只读角色只需授权一次；
- 临时库与测试角色已清理。

## M2 验证记录

- 目录同步：7 张表、43 个列；
- 指标种子：7 个指标，全部带 `base_table` 和口径版本；
- 管理员同步成功，普通用户同步返回 403；
- Schema Linking 实测：
  - “本月一厂的良率” → 良率指标 + 生产记录 + 工厂/产线/工单/产品，置信度 HIGH；
  - “最近良率怎么样” → 良率指标 + 两条歧义提示（时间、工厂）；
  - “二厂当前在产的工单” → 工单表 + 工厂/产线/产品，时间歧义提示；
  - “昨天各工厂的产量” → 产量指标 + 工厂维度，无歧义；
  - “把三厂也加上，按产线看” → 产线维度；多轮上下文留给 M6 处理。
- 选表时跳过行级权限列和外键列（`*_id`），避免“工厂/产线”把所有事实表都拉进来。

## M3 验证记录

- 单测新增 `SqlResponseParserTest` 4 条、`PromptBuilderTest` 2 条，总计 **28/28**；
- 用本地 mock OpenAI 服务端到端验证：
  - “昨天各工厂的产量是多少” → `SUCCESS`，1 次生成，demo 用户只返回 F1；
  - 故意让第一次返回坏 SQL → 触发自纠错，第 3 次得到正确结果；
  - “请只回复澄清” → `CLARIFICATION`，返回澄清问题；
- EXPLAIN 预检把“未知列/语法错”归类为可重试的 `SQL_EXECUTION_FAILED`，不再误报为 `SQL_EXPLAIN_FAILED`；
- 审计记录成功、失败、澄清三类轮次。

## M4 验证记录

- SSE 事件顺序：`session → plan → sql → guard → rows → chart → summary → audit → done`；失败发 `error`，歧义发 `clarify`；
- `apps/ai-query/frontend` `pnpm typecheck`、`pnpm build` 通过；
- 框架前端 `frontend` `pnpm typecheck` 通过（`stream` 改动兼容 `streamChat`）；
- 前端页面包含登录、数据源选择、问题输入、Plan/SQL/护栏/结果/结论/审计展示。

## 真实模型验证（2026-12-10）

用 Claude Code 环境里的 Anthropic 兼容接口，模型 `deepseek-flash`，跑 M0 的 10 个演示问题：

- 7 题直接返回结果，3 题澄清：Q08 缺时间范围、Q09 诊断型问题、Q10 缺多轮上下文；
- 10 题均为 1 次生成成功，没有触发护栏拒绝、执行失败或自纠错；
- 平均约 4 秒/题；
- RLS 验证：demo 只看到一厂，viewer2 只看到二厂，demo 查二厂返回 0 行；
- 完整记录见 `docs/specs/eval/runs/20261210-real-model-deepseek-flash.md`。

真实模型测试暴露并修复了两个问题：

1. “昨天”按参考日期前一日解析，导致 12-08 而不是 12-09；将业务“今天”固定为 `2026-12-10`，数据截止 `2026-12-09`；
2. viewer2 查“各工厂产量”时工厂维度未做 RLS，出现未授权工厂 0 行；给工厂维度加回 RLS，并把编码→id 映射移到元数据表 `aq_factory_scope`。

## M5 验证记录

真实模型多轮验证（`deepseek-flash`）：

- “昨天各工厂产量” → 同一 session 追问“按产线看” → 第 2 轮 `SUCCESS`，5 行，SQL 在上一轮基础上增加产线分组；
- “哪个产品型号次品最多” → `CLARIFICATION`；同一 session 回答“最近 30 天” → `SUCCESS`，3 行；
- SSE 第 1 轮返回 `sessionId=5`，第 2 轮回传后 `SUCCESS`，5 行；
- 多轮上下文只带问题/SQL/表/状态，不带结果行和完整聊天历史；
- 报告：`docs/specs/eval/runs/20261210-multiturn-deepseek-flash.md`。

前端 `pnpm typecheck`、`pnpm build` 通过（含 ECharts）。

## M7 验证记录

- 真实模型 `deepseek-flash` 跑 11 条 verified 用例：**9 通过 / 2 失败，通过率 81.8%**；
- 失败用例 V06/V07 是结果正确但列别名/顺序与期望不同（`order_no` vs `work_order_no`），暴露评测列映射需要支持语义别名；
- 报告：`docs/specs/eval/runs/20261210-eval-deepseek-flash.md`；
- 后端单测 37 条通过。

## 学习中心

后端启动后打开 `http://127.0.0.1:8081/learning.html`（当前调试实例为 `http://127.0.0.1:18088/learning.html`）。

- 12 个章节，5 个阶段：设计观、确定性内核、理解与生成、流式与多轮、体验与评测；
- 每章包含目标、关键概念、相关代码、可运行练习、自测题；
- 练习类型：SQL 守卫检查、自然语言取数、Schema Linking、Prompt 预览、SSE 事件流、多轮追问、评测运行；
- 章节数据在 `src/main/resources/static/learning-path.json`，页面在 `learning.html/css/js`；
- 学习接口在 `LearningController`：`/api/learning/overview`、`/guard-check`、`/link-summary`、`/prompt-preview`，只做观察/静态校验，不执行用户 SQL。

## 阿里 OCR 评审修复记录

2026-12-10 用 `alibaba/open-code-review` 对 M0–M2 做了评审，报告 46 条。已修复确认的高/中危问题：

- **CTE 名字碰撞绕过**：`with pg_class as (...) select * from pg_catalog.pg_class` 不再跳过系统 schema 校验；
- **表白名单落地**：`SqlGuard` 现在接收 `CatalogService.allowedTableNames`，未登记、停用、SECRET 表一律拒绝；
- **EXPLAIN 预检接线**：执行前用 `EXPLAIN (FORMAT JSON)` 检查 `Plan Rows` / `Total Cost`，超限返回 `SQL_SCAN_LIMIT`；
- **审计记录 scope**：成功和失败轮次的 `detail_json` 都记录实际工厂 scope；
- **错误语义**：`DATASOURCE_UNAVAILABLE`→503、`SQL_TIMEOUT`→504、权限类→403、执行失败→500；登录失败统一 401；
- **种子数据**：`aq_datasource` / `aq_metric` / `aq_dimension` 序列推进；指标同义词按 `code` 关联，不依赖固定主键；
- **认证边界**：原始 SQL 调试接口改为管理员专用；`/catalog` 管理员专用；登录错误响应统一；Bearer 大小写兼容；token 过期清理；账号配置启动校验；
- **目录安全**：`load` 过滤 `SECRET` 表和 PII 列，检查数据源 `enabled`，未知数据源快速失败；
- **其他**：`obj_description(oid,'pg_class')`、`Locale.ROOT` 归一化、scope 表 schema 从配置推导、查询模板默认超时、DataSourceRegistry 初始化失败清理。

刻意延后到 M8/后续的点：

- Catalog 同步的批量写入与“源表删除后禁用陈旧元数据”（MES 大 schema 时处理）；
- 数据源“测试连接”的真实健康检查（当前只做配置展示）；
- `/link` 仍向登录用户返回选中表/列元数据（取数链路需要；M8 接 MES 时再按数据源权限收敛）；
- `pom.xml` 的 `SNAPSHOT` 版本（与 `ai-learn` 保持一致，属于项目级版本策略）。

## 固定口径

- 演示库数据截止：`2026-12-09`；业务“今天”固定为 `2026-12-10`，所以“昨天”= `2026-12-09`；
- 时区：`Asia/Shanghai`；
- 演示账号：`demo`（只能看一厂）、`viewer2`（只能看二厂）、`admin`（全部）；
- 查询库使用独立只读角色 `ai_query_ro`，不允许 owner/superuser。

## 不做什么

- 不做任意 SQL 编辑器；
- 不做写操作；
- 不做跨数据源 JOIN；
- 不把 NL2SQL 放进框架（只有一个消费者时先不抽象）；
- 不把结果全量存进审计（只存 schema、行数、哈希和必要摘要）。
