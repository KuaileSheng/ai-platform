# 真实模型运行记录（deepseek-flash）

- 日期：2026-12-10
- 模型：deepseek-flash（经 Claude Code 环境 Anthropic 兼容接口）
- 数据源：demo（演示库，业务今天 2026-12-10）
- 用户：admin（功能验证；RLS 另行验证）

| # | 问题 | HTTP | 状态 | 尝试 | 行数 | 耗时 | SQL/错误 |
|---|---|---|---|---|---|---|---|
| Q01 | 昨天各工厂的产量是多少？ | 200 | SUCCESS | 1 | 3 | 3.8s | SELECT f.name AS factory_name, SUM(r.output_qty) AS total_output_qty FROM demo_mes.mes_production_record r JOIN demo_mes.mes_work_order w ON r.work_order_id = w… |
| Q02 | 本月一厂的良率是多少？ | 200 | SUCCESS | 1 | 1 | 4.6s | SELECT f.name AS factory_name,        SUM(pr.good_qty)::numeric / NULLIF(SUM(pr.output_qty), 0) AS yield_rate FROM demo_mes.mes_production_record pr JOIN demo_m… |
| Q03 | 最近 7 天次品率最高的 5 条产线 | 200 | SUCCESS | 1 | 5 | 6.3s | SELECT l.name AS line_name, sum(pr.defect_qty)::numeric / nullif(sum(pr.output_qty), 0) AS defect_rate FROM demo_mes.mes_production_record pr JOIN demo_mes.mes_… |
| Q04 | 上周一厂和二厂的报废数量对比 | 200 | SUCCESS | 1 | 2 | 4.3s | SELECT f.name AS factory_name, SUM(r.scrap_qty) AS scrap_qty FROM demo_mes.mes_production_record r JOIN demo_mes.mes_work_order w ON r.work_order_id = w.id JOIN… |
| Q05 | 9 月每天一厂的产量趋势 | 200 | SUCCESS | 1 | 0 | 3.5s | select pr.production_date as production_date, sum(pr.output_qty) as output_qty from demo_mes.mes_production_record pr join demo_mes.mes_work_order wo on pr.work… |
| Q06 | 二厂当前在产的工单有哪些？ | 200 | SUCCESS | 1 | 2 | 2.4s | SELECT wo.order_no AS order_no, f.name AS factory_name, l.name AS line_name, p.name AS product_name, wo.plan_qty AS plan_qty, wo.planned_start AS planned_start,… |
| Q07 | 昨天夜班比白班产量高多少？ | 200 | SUCCESS | 1 | 1 | 4.3s | WITH shift_output AS (SELECT COALESCE(SUM(output_qty) FILTER (WHERE shift = 'DAY'), 0) AS day_output, COALESCE(SUM(output_qty) FILTER (WHERE shift = 'NIGHT'), 0… |
| Q08 | 哪个产品型号的次品最多？ | 200 | CLARIFICATION | 1 | 0 | 4.2s | 请确认统计的时间范围：是本月、上月、本年，还是全部历史数据？ |
| Q09 | 一厂良率为什么下降？ | 200 | CLARIFICATION | 1 | 0 | 1.7s | “一厂良率下降”需要明确对比时间范围，请指定要分析的时间段及对比基准（例如“本月 vs 上月”或“本周 vs 上周”）。 |
| Q10 | 把三厂也加上，按产线看 | 200 | CLARIFICATION | 1 | 0 | 3.2s | 当前上下文中没有可用的指标，按产线需要统计什么？（例如产量、工单数、达成率等，并请补充统计的时间范围） |

## 明细

### Q01 昨天各工厂的产量是多少？
- 状态：SUCCESS；尝试：1；行数：3；耗时：3.8s；置信度：HIGH
```sql
SELECT f.name AS factory_name, SUM(r.output_qty) AS total_output_qty FROM demo_mes.mes_production_record r JOIN demo_mes.mes_work_order w ON r.work_order_id = w.id JOIN demo_mes.mes_factory f ON w.factory_id = f.id WHERE r.production_date = DATE '2026-12-09' GROUP BY f.name ORDER BY total_output_qty DESC
```
- 结果样例：`[{"factory_name": "二厂", "total_output_qty": 460}, {"factory_name": "一厂", "total_output_qty": 418}, {"factory_name": "三厂", "total_output_qty": 218}]`

### Q02 本月一厂的良率是多少？
- 状态：SUCCESS；尝试：1；行数：1；耗时：4.6s；置信度：HIGH
```sql
SELECT f.name AS factory_name,
       SUM(pr.good_qty)::numeric / NULLIF(SUM(pr.output_qty), 0) AS yield_rate
FROM demo_mes.mes_production_record pr
JOIN demo_mes.mes_work_order wo ON pr.work_order_id = wo.id
JOIN demo_mes.mes_factory f ON wo.factory_id = f.id
WHERE pr.production_date >= DATE '2026-12-01'
  AND pr.production_date < DATE '2027-01-01'
  AND f.name = '一厂'
GROUP BY f.name
```
- 结果样例：`[{"factory_name": "一厂", "yield_rate": 0.9561870929544108}]`

### Q03 最近 7 天次品率最高的 5 条产线
- 状态：SUCCESS；尝试：1；行数：5；耗时：6.3s；置信度：HIGH
```sql
SELECT l.name AS line_name, sum(pr.defect_qty)::numeric / nullif(sum(pr.output_qty), 0) AS defect_rate FROM demo_mes.mes_production_record pr JOIN demo_mes.mes_work_order wo ON pr.work_order_id = wo.id JOIN demo_mes.mes_line l ON wo.line_id = l.id WHERE pr.production_date >= DATE '2026-12-04' AND pr.production_date <= DATE '2026-12-10' GROUP BY l.id, l.name HAVING sum(pr.output_qty) > 0 ORDER BY defect_rate DESC LIMIT 5
```
- 结果样例：`[{"line_name": "一厂一线", "defect_rate": 0.047325102880658436}, {"line_name": "三厂一线", "defect_rate": 0.04208754208754209}, {"line_name": "一厂二线", "defect_rate": 0.040123456790123455}, {"line_name": "二厂一线", "defect_rate": 0.038348082595870206}, {"line_name": "二厂二线", "defect_rate": 0.037800687285223365}]`

### Q04 上周一厂和二厂的报废数量对比
- 状态：SUCCESS；尝试：1；行数：2；耗时：4.3s；置信度：HIGH
```sql
SELECT f.name AS factory_name, SUM(r.scrap_qty) AS scrap_qty FROM demo_mes.mes_production_record r JOIN demo_mes.mes_work_order w ON r.work_order_id = w.id JOIN demo_mes.mes_factory f ON w.factory_id = f.id WHERE r.production_date >= DATE '2026-11-30' AND r.production_date < DATE '2026-12-07' AND f.name IN ('一厂', '二厂') GROUP BY f.name ORDER BY f.name
```
- 结果样例：`[{"factory_name": "一厂", "scrap_qty": 28}, {"factory_name": "二厂", "scrap_qty": 30}]`

### Q05 9 月每天一厂的产量趋势
- 状态：SUCCESS；尝试：1；行数：0；耗时：3.5s；置信度：HIGH
```sql
select pr.production_date as production_date, sum(pr.output_qty) as output_qty from demo_mes.mes_production_record pr join demo_mes.mes_work_order wo on pr.work_order_id = wo.id join demo_mes.mes_factory f on wo.factory_id = f.id where f.name = '一厂' and pr.production_date >= date '2026-09-01' and pr.production_date < date '2026-10-01' group by pr.production_date order by pr.production_date
```

### Q06 二厂当前在产的工单有哪些？
- 状态：SUCCESS；尝试：1；行数：2；耗时：2.4s；置信度：MEDIUM
```sql
SELECT wo.order_no AS order_no, f.name AS factory_name, l.name AS line_name, p.name AS product_name, wo.plan_qty AS plan_qty, wo.planned_start AS planned_start, wo.planned_end AS planned_end, wo.status AS status FROM demo_mes.mes_work_order wo JOIN demo_mes.mes_factory f ON wo.factory_id = f.id LEFT JOIN demo_mes.mes_line l ON wo.line_id = l.id LEFT JOIN demo_mes.mes_product p ON wo.product_id = p.id WHERE f.name = '二厂' AND wo.status = 'IN_PROGRESS' ORDER BY wo.order_no
```
- 结果样例：`[{"order_no": "WO-2026-1104", "factory_name": "二厂", "line_name": "二厂二线", "product_name": "童装外套", "plan_qty": 9000, "planned_start": "2026-11-20", "planned_end": "2026-12-09", "status": "IN_PROGRESS"}, {"order_no": "WO-2026-1202", "factory_name": "二厂", "line_name": "二厂一线", "product_name": "运动长裤", "plan_qty": 5000, "planned_start": "2026-12-01", "planned_end": "2026-12-09", "status": "IN_PROGRESS"}]`

### Q07 昨天夜班比白班产量高多少？
- 状态：SUCCESS；尝试：1；行数：1；耗时：4.3s；置信度：HIGH
```sql
WITH shift_output AS (SELECT COALESCE(SUM(output_qty) FILTER (WHERE shift = 'DAY'), 0) AS day_output, COALESCE(SUM(output_qty) FILTER (WHERE shift = 'NIGHT'), 0) AS night_output FROM demo_mes.mes_production_record WHERE production_date = DATE '2026-12-09') SELECT day_output, night_output, night_output - day_output AS night_minus_day FROM shift_output
```
- 结果样例：`[{"day_output": 573, "night_output": 523, "night_minus_day": -50}]`

### Q08 哪个产品型号的次品最多？
- 状态：CLARIFICATION；尝试：1；行数：0；耗时：4.2s；置信度：HIGH
- 澄清：请确认统计的时间范围：是本月、上月、本年，还是全部历史数据？
- 歧义：未识别明确的时间范围（如昨天、本月、2026-09）

### Q09 一厂良率为什么下降？
- 状态：CLARIFICATION；尝试：1；行数：0；耗时：1.7s；置信度：HIGH
- 澄清：“一厂良率下降”需要明确对比时间范围，请指定要分析的时间段及对比基准（例如“本月 vs 上月”或“本周 vs 上周”）。
- 歧义：未识别明确的时间范围（如昨天、本月、2026-09）

### Q10 把三厂也加上，按产线看
- 状态：CLARIFICATION；尝试：1；行数：0；耗时：3.2s；置信度：HIGH
- 澄清：当前上下文中没有可用的指标，按产线需要统计什么？（例如产量、工单数、达成率等，并请补充统计的时间范围）
- 歧义：未识别明确的时间范围（如昨天、本月、2026-09）

## 汇总

- 10 题中 **7 题直接返回结果**，3 题请求澄清：
  - Q08 “哪个产品型号的次品最多”缺少时间范围；
  - Q09 诊断型问题需要明确比较区间；
  - Q10 缺少上一轮上下文和指标口径（多轮能力在 M6）。
- 10 题均为 **1 次生成成功**，没有触发护栏拒绝、执行失败或自纠错。
- 平均耗时约 4.0 秒/题（不含前端）。
- Q05 返回 0 行是预期：演示数据从 2026-11 开始，9 月没有数据。

## 行级权限验证（同一问题，不同账号）

| 账号 | 可见范围 | “昨天各工厂产量”结果 |
|---|---|---|
| demo | 一厂 | 仅 `一厂 418` |
| viewer2 | 二厂 | 仅 `二厂 460` |
| demo 查二厂工单 | 一厂 | 0 行 |

说明：工厂维度也开启了 RLS，避免出现“未授权工厂 0 行”这种泄露工厂名称、误导业务的输出。
