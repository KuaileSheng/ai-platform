# 工作区状态

> 快照日期：2026-12-03。切换分支、新建业务仓、任务收尾时更新。

## 仓库

| 仓库 | 路径 | 角色 | 当前分支 | 版本/状态 |
|---|---|---|---|---|
| `ai-platform-parent` | `C:\IdeaProjects\ai-platform-parent` | 框架仓 | `main` | 见 `VERSION` |
| `ai-learn` | `C:\IdeaProjects\ai-learn` | 业务仓 | 待初始化 Git | 第一个垂直切片 |
| `ai-learn-prototype` | `C:\IdeaProjects\ai-learn-prototype` | 原型仓 | `main` | 第一个业务原型 |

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

- 建立框架仓基础约束；
- 下一步拆分 `ai-learn` 通用能力到框架仓。

## 维护规则

- 任务分析开始前读本文件；
- 切换分支、新建业务仓、任务收尾时更新；
- 框架仓与业务仓分别提交，禁止混提。
