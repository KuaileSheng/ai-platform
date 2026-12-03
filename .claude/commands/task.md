---
description: AI Platform 开发流水线：需求分析 → 开发派发 → 评审，FAIL 返工
argument-hint: <用一句话描述本次需求>
---

# AI Platform 开发流水线

用户需求：$ARGUMENTS

严格按三阶段执行，调度层不直接写业务代码。

## 阶段 1：需求分析

启动 `task-analyst`，传入需求原文。等待任务规格返回。

- 有会改变实现方向的开放问题，先向用户确认；
- 其余风险进入规格。

## 阶段 2：开发派发

按任务类型派发：

- 后端 → `backend-dev`
- 前端 → `frontend-dev`
- AI 能力 → `ai-dev`
- 原型 → `prototype-dev`
- 前后端联动 → 同时启动 `backend-dev` 和 `frontend-dev`
- 纯文档 → 调度层按规格直接修改

把任务规格原文和验证要求传给开发 agent。

## 阶段 3：评审

启动 `task-reviewer`，传入：

- 任务规格；
- 开发 agent 的改动清单与验证结果；
- 涉及仓库路径。

- `PASS` / `PASS with notes`：汇总交付、验证、notes；
- `FAIL`：把问题发回对应开发 agent，修复后重走评审；
- 同一轮最多返工 2 次。

## 纪律

- 不代替子 agent 写业务代码；
- 不做 git 提交、推送、发布；
- 跨仓任务逐仓说明、逐仓验证；
- 契约变化必须同步文档；
- 每阶段向用户简报派发对象和关键结论。
