# AI Platform

企业 AI 助手工程仓库：框架后端、框架前端、业务垂直切片和交互原型放在同一个 Monorepo 中，各自的提交历史和版本标签完整保留。

## 目录

```text
ai-platform/
├─ backend/            框架后端（原 ai-platform-parent）
├─ frontend/           框架前端包（原 ai-platform-front）
├─ apps/
│  └─ ai-learn/        业务垂直切片（原 ai-learn）
├─ prototype/          交互原型（原 ai-learn-prototype）
├─ scripts/            工作区脚本
├─ AGENTS.md           仓库规则
└─ pom.xml             Maven 聚合构建
```

## 组件版本

| 组件 | 版本文件 | 标签前缀 |
|---|---|---|
| `backend` | `backend/VERSION` | `v*` |
| `frontend` | `frontend/VERSION` | `front-v*` |
| `apps/ai-learn` | `apps/ai-learn/VERSION` | `ai-learn-v*` |
| `prototype` | `prototype/VERSION` | `proto-v*` |

## 快速开始

环境：JDK 25、Maven、Node 26、pnpm、PostgreSQL 18。

```bash
# 后端：框架 + 业务
mvn -f pom.xml clean install
java -jar apps/ai-learn/target/ai-learn-0.0.1-SNAPSHOT.jar

# 框架前端
cd frontend
pnpm install
pnpm typecheck

# 业务前端
cd ../apps/ai-learn/frontend
pnpm install
pnpm dev
```

默认地址：

```text
后端       http://localhost:8080
业务前端   http://localhost:5175
学习中心   http://localhost:8080/learning.html
```

演示账号：

```text
demo / demo123      普通用户，企业范围
admin / admin123    配置管理员，开放范围
```

## 一键验证

```bash
bash scripts/build-all.sh
```

## 历史

三个仓库通过 `git subtree` 合并，原提交历史和标签均保留在对应子目录下。
