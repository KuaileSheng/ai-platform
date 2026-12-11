# 评测运行记录（deepseek-flash）

- 日期：2026-12-10
- 模型：`deepseek-flash`（Claude Code 环境 Anthropic 兼容接口）
- 用例：`src/main/resources/eval/cases-verified.jsonl`，11 条 verified
- 接口：`POST /api/query/eval/run`

## 最终运行（runId=3）

| 指标 | 值 |
|---|---|
| 总数 | 11 |
| 通过 | 9 |
| 失败 | 2 |
| 通过率 | 81.8% |

失败用例：

| # | 问题 | 失败分类 | 原因 |
|---|---|---|---|
| V06 | 二厂当前在产的工单有哪些？ | L4_JOIN | 模型把 `order_no` 别名成 `work_order_no`，结果集比对按列名映射失败 |
| V07 | 昨天夜班比白班产量高多少？ | L5_TIME | SQL 结果正确，但列别名/顺序与期望不同（`day_output/night_output/night_minus_day`） |

## 说明

- 这两条不是 SQL 结果错误，而是**评测列别名映射不够宽松**：语义相同的列名（`order_no` / `work_order_no`）和顺序变化被当成失败。
- 其余 9 条覆盖时间/分组、良率口径、Top-N、联表对比、空数据、诊断澄清、Prompt 注入拒绝、RLS 权限。
- V11 “二厂昨天产量（demo）”本轮通过：模型没有用 `COALESCE` 把无授权行变成 0，返回空结果。
- 评测结果保存在 `aq_eval_run` / `aq_eval_result`，可通过 `GET /api/query/eval/runs/{id}` 查看。
- 后续改进：给评测列增加语义别名（如 `order_no|work_order_no`），或按列类型/位置做更稳健的映射。
