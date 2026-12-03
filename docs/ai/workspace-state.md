# 工作区状态

> 快照日期：2026-12-03。切换分支、新建业务仓、任务收尾时更新。

## 仓库

| 仓库 | 路径 | 角色 | 当前分支 | 版本/状态 |
|---|---|---|---|---|
| `ai-platform-parent` | `C:\IdeaProjects\ai-platform-parent` | 框架仓 | `main` | 见 `VERSION` |
| `ai-learn` | `C:\IdeaProjects\ai-learn` | 业务仓 | `main` | 已接入框架 0.3.0，`ai-learn-v0.4.0` |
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

- 框架 v0.3.0：Maven 多模块、Starter、通用能力迁移完成；
- `ai-learn` 已依赖 Starter 并保留认证、业务工具、学习中心、报表实验；
- 下一步：Vue 复用包与业务 PRD/specs。

## 维护规则

- 任务分析开始前读本文件；
- 切换分支、新建业务仓、任务收尾时更新；
- 框架仓与业务仓分别提交，禁止混提。
