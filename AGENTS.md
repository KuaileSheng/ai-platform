# AI Platform · Monorepo 规则

本仓是 AI Platform 的单仓工程，服务 **多角色 + 成熟任务流水线 + 可复用框架**。适用于 Claude Code、Codex、Cursor 等工具。

## 1. 目录与职责

| 目录 | 角色 | 职责 |
|---|---|---|
| `backend/` | 框架后端 | 通用 AI 能力、Starter、SPI、契约、测试 |
| `frontend/` | 框架前端 | 通用请求、SSE、消息与引用组件 |
| `apps/ai-learn/` | 业务仓 | 第一个垂直切片：知识库 + 对话 + 业务工具 |
| `prototype/` | 原型仓 | 交互原型、mock、页面规格，不作为生产实现 |
| `scripts/` | 工作区 | 一键构建、验证脚本 |

依赖方向：

```text
apps/ai-learn ──> backend
apps/ai-learn/frontend ──> frontend
prototype ──> 只提供交互参考
```

## 2. 组件边界

- `backend/` 不出现业务包名、业务表名和业务工具名；
- `frontend/` 不含业务页面、业务 API 路径和业务规则；
- `apps/ai-learn/` 可以依赖框架，不复制框架源码；
- `prototype/` 不替代 PRD，业务规则必须先有 PRD 和规格；
- 跨组件改动必须说明影响范围。

## 3. 构建

```bash
# 后端：框架 + 业务
mvn -f pom.xml clean install

# 框架前端
cd frontend && pnpm install && pnpm typecheck

# 业务前端
cd apps/ai-learn/frontend && pnpm install && pnpm build

# 一键
bash scripts/build-all.sh
```

## 4. 版本与标签

各组件独立版本，标签前缀区分：

```text
backend      v0.x
frontend     front-v0.x
ai-learn     ai-learn-v0.x
prototype    proto-v0.x
```

根仓版本见 `VERSION`，只表示 Monorepo 结构版本，不替代组件版本。

## 5. 修改约定

- 新能力优先做成 Starter、SPI 或可复用包；
- 契约变化必须同步文档、`CHANGELOG.md` 和必要的 `BREAKING-CHANGES.md`；
- 数据库迁移只维护所属组件的表；
- 不提交密钥、token、`.env`；
- 只提交自己修改的路径；
- 不执行 git 提交、推送、发布，除非用户明确要求。

## 6. 多角色

| 任务 | 入口 |
|---|---|
| 需求分析 | `backend/CLAUDE-BACKEND.md`、PRD 模板 |
| 后端开发 | `backend/CLAUDE-BACKEND.md` |
| 前端开发 | `backend/CLAUDE-FRONTEND.md` |
| AI 能力 | `backend/CLAUDE-AI.md` |
| 原型 | `backend/CLAUDE-PROTOTYPE.md` |
| 评审 | `backend/CLAUDE-REVIEW.md` |

## 7. 当前状态

- 后端 `v0.7.1`：框架、回答范围、联网检索；
- 框架前端 `front-v0.2.0`；
- 业务仓 `ai-learn-v0.6.2`：对话、知识库、工具确认、学习中心；
- 原型 `proto-v0.3.0`。
