# 工作区状态

> 快照日期：2026-12-03。切换分支、新建业务仓、任务收尾时更新。

## 仓库

| 组件 | 路径 | 角色 | 当前分支 | 版本/状态 |
|---|---|---|---|---|
| `backend` | `backend/` | 框架后端 | `main` | `0.7.1` |
| `frontend` | `frontend/` | 框架前端 | `main` | `front-v0.2.0` |
| `apps/ai-learn` | `apps/ai-learn/` | 业务仓 | `main` | `ai-learn-v0.6.2` |
| `prototype` | `prototype/` | 原型仓 | `main` | `proto-v0.3.0` |

## 本机环境

| 项 | 值 |
|---|---|
| JDK | 25 |
| Spring Boot | 4.1.x |
| Spring AI | 2.0.x |
| 数据库 | PostgreSQL 18 |
| 前端 | Vue 3 + Vite |
| 包管理 | Maven / pnpm |

## 当前任务

- 框架后端 `v0.7.1`：回答范围、联网检索与学习中心同步；
- 框架前端 `front-v0.2.0`：联网来源展示；
- `apps/ai-learn` `ai-learn-v0.6.2`：对话、知识库、工具确认、本仓速学；
- Monorepo：四组件已通过 `git subtree` 合并，构建与路径已适配；
- 下一步：CI 接入、更多可复用前端能力。

## 维护规则

- 任务分析开始前读本文件；
- 切换分支、新建组件、任务收尾时更新；
- 组件边界不变；提交统一在 Monorepo 根进行，只改自己负责的路径。
