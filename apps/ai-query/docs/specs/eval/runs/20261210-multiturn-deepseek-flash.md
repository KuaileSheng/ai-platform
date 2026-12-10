# 多轮取数运行记录（deepseek-flash）

- 日期：2026-12-10
- 模型：`deepseek-flash`（经 Claude Code 环境 Anthropic 兼容接口）
- 数据源：demo，业务今天 `2026-12-10`
- 用户：admin

## 场景 1：先看各工厂，再按产线拆开

```text
第 1 轮：昨天各工厂的产量是多少？
第 2 轮：按产线看（同一 sessionId）
```

结果：

- 第 1 轮 `SUCCESS`，3 行；
- 第 2 轮 `SUCCESS`，5 行；
- 第 2 轮 SQL 在上一轮 SQL 基础上增加了 `mes_line` 和 `GROUP BY line`，没有重新猜测业务意图。

## 场景 2：澄清后补充时间范围

```text
第 1 轮：哪个产品型号的次品最多？
→ CLARIFICATION：请补充时间范围
第 2 轮：最近 30 天（同一 sessionId）
```

结果：

- 第 1 轮 `CLARIFICATION`；
- 第 2 轮 `SUCCESS`，3 行；
- SQL 使用 `production_date between '2026-11-11' and '2026-12-10'`，按产品汇总 `defect_qty`，Top 10。

## 场景 3：SSE 多轮

```text
POST /api/query/stream  第 1 轮 → sessionId=5，SUCCESS，3 行
POST /api/query/stream  第 2 轮带 sessionId=5 → SUCCESS，5 行
```

前端拿到 `session` 事件里的 `sessionId` 后，下一轮自动回传，不需要自己维护上一轮 SQL。

## 设计要点

- 多轮只传“问题 + SQL + 涉及表 + 状态”，不把结果行和完整聊天历史塞回模型；
- 最近一轮是 `CLARIFICATION` 时，Prompt 会带上“上一轮系统请求了澄清”，但不会把上一轮的澄清问题当成新问题；
- 上一轮涉及的表会合并进本轮 Schema Linking，避免“按产线看”只链接到产线维度；
- 所有 SQL 仍然完整走 Guard、EXPLAIN 预检、只读执行和 RLS。
