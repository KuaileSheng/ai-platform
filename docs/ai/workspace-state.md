# 工作区状态

> 快照日期：2026-12-03。切换分支、新建业务仓、任务收尾时更新。

## 仓库

| 仓库 | 路径 | 角色 | 当前分支 | 版本/状态 |
|---|---|---|---|---|
| `ai-platform-parent` | `C:\IdeaProjects\ai-platform-parent` | 框架仓 | `main` | `0.7.0` |
| `ai-platform-front` | `C:\IdeaProjects\ai-platform-front` | 框架前端仓 | `main` | `0.1.0` |
| `ai-learn` | `C:\IdeaProjects\ai-learn` | 业务仓 | `main` | `ai-learn-v0.6.1` |
| `ai-learn-prototype` | `C:\IdeaProjects\ai-learn-prototype` | 原型仓 | `main` | `proto-v0.3.0` |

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

- 框架 `v0.6.0`：按角色区分企业受限 / 开放回答范围；
- 框架前端 `v0.1.0`：抽出 `@ai-platform/request`、`@ai-platform/chat`；
- `ai-learn` `v0.6.0`：复用框架前端包，并接入角色化回答范围；
- 下一步：CI 接入、更多可复用前端能力。

## 维护规则

- 任务分析开始前读本文件；
- 切换分支、新建业务仓、任务收尾时更新；
- 框架仓与业务仓分别提交，禁止混提。
