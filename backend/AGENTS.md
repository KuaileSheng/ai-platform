# AI Platform 工程入口（跨工具）

本仓是 AI Platform 框架仓，服务 **多仓 + 多角色 + 成熟任务流水线**。适用于 Claude Code、Codex、Cursor 等工具。

## 1. 工作区与仓库地图

| 仓库 | 路径 | 角色 | 职责 |
|---|---|---|---|
| `ai-platform-parent` | `C:\IdeaProjects\ai-platform-parent` | 框架仓 | 通用 AI 能力、Starter、生成器、Skills、契约与测试 |
| `ai-platform-front` | `C:\IdeaProjects\ai-platform-front` | 框架前端仓 | 通用请求与对话组件，供业务前端复用 |
| `ai-learn` | `C:\IdeaProjects\ai-learn` | 业务仓 | 第一个垂直切片：知识库 + 对话 + 业务工具 |
| `ai-learn-prototype` | `C:\IdeaProjects\ai-learn-prototype` | 原型仓 | ai-learn 的交互原型、mock、规格与截图，不作为生产实现 |

约定：

- 框架仓只放通用能力，禁止出现业务包名、业务表名、业务工具名。
- 业务仓独立提交，依赖框架版本，不复制框架源码。
- 依赖方向：业务仓 → 框架仓。
- 新增业务仓时，必须同步更新 `docs/ai/workspace-state.md`。

## 2. 推荐阅读顺序

1. 本文件；
2. `docs/ai/README.md`；
3. 运行 `python scripts/build-ai-context.py --task <task>` 生成本任务上下文；
4. 按角色读专项文档：
   - 后端：`CLAUDE-BACKEND.md`
   - 前端：`CLAUDE-FRONTEND.md`
   - AI 能力：`CLAUDE-AI.md`
   - 原型：`CLAUDE-PROTOTYPE.md`
   - 评审：`CLAUDE-REVIEW.md`
5. 契约与版本：`docs/contracts/README.md`、`docs/versioning.md`；
6. 运行与验证：`docs/ai/runbook.md`。

文档冲突时优先级：

```text
运行配置/构建配置 > 源码 > 契约文件 > AGENTS/CLAUDE*.md > 普通文档
```

## 3. 任务类型

任务必须归入以下类型之一，再按 `docs/ai/task-routing.json` 读取上下文：

| 类型 | 用途 |
|---|---|
| `framework-backend` | 框架 Java 模块、Starter、自动装配 |
| `framework-frontend` | Vue 复用包、页面、SSE 组件 |
| `ai-capability` | 模型网关、Prompt、Tool、RAG、Eval、Guardrail |
| `db-migration` | 框架表、索引、迁移脚本 |
| `business-integration` | 业务仓接入框架、SPI 实现、示例验证 |
| `prototype` | 业务原型、交互、mock、规格与截图 |
| `release` | 版本号、CHANGELOG、标签、升级说明 |
| `docs` | 架构、ADR、接入文档 |

## 4. 角色与边界

| 角色 | 职责 | 禁止 |
|---|---|---|
| 任务分析 | 需求拆解、风险、验收标准 | 直接写业务代码 |
| 后端开发 | api/core/web/starter、迁移、测试 | 写业务规则、跨模块直查表 |
| 前端开发 | 复用包、页面、请求、SSE、测试 | 复制组件、手写后端类型 |
| AI 能力开发 | 模型、Prompt、Tool、RAG、Eval | 把业务规则写进 Prompt 或框架 |
| 原型开发 | 交互、mock、规格、截图 | 接真实接口、复制到生产、替代 PRD |
| 评审 | 边界、契约、测试、安全 | 只做风格评论、替代确定性门禁 |
| 发布 | 版本、CHANGELOG、标签 | 跳过测试或破坏性变更记录 |

## 5. 契约规则

契约变化必须在同一任务内同步：

- 实体、DTO/VO、枚举；
- 接口路径、请求/响应结构；
- 配置项与默认值；
- 数据库表、索引、迁移；
- 权限码、菜单 ID、错误码；
- Prompt、Tool schema、Agent 流程；
- 知识库文档与 `CHANGELOG.md`；
- 破坏性变更写入 `BREAKING-CHANGES.md`。

契约细节见 `docs/contracts/README.md`。PRD、规格说明、ADR 模板见 `docs/templates/README.md`。

### 原型与 PRD 的边界

- 原型只作为交互参考，**不能替代 PRD**。
- PRD 必须写清业务规则、权限、数据口径、异常和验收标准。
- 原型确认后，规格移交业务仓 `docs/specs/`，生产实现以 PRD + 规格为准。
- 没有 PRD/规格、只有原型的任务，视为需求未确认。

## 6. 多仓提交

- 框架改动只在框架仓提交。
- 业务仓改动只在业务仓提交。
- 同一次需求涉及多仓时，分仓 `git diff`、分仓提交，禁止混提。
- 提交前检查文件清单，剔除并行任务和本地环境文件。
- 不提交 `.env`、密钥、日志、`target/`、`node_modules/`。

## 7. 版本与发布

- 版本号在 `VERSION`；
- 每个版本更新 `CHANGELOG.md`；
- 破坏性变更写入 `BREAKING-CHANGES.md`；
- 打与 `VERSION` 一致的 `vX.Y.Z` 标签；
- 详细规则见 `docs/versioning.md`。

## 8. 安全与数据

- 模型密钥、数据库密码、Token 不进代码和日志。
- 租户隔离、逻辑删除、审计字段是默认要求。
- 工具调用必须鉴权、可审计；危险操作必须人工确认。
- 用户数据进入模型前必须脱敏或明确授权。
- 详细规则见 `SECURITY.md`。

## 9. 经验沉淀

任务结束后，可复用的规则必须回写：

- 通用规则：`.agents/skills/`；
- 本项目规则：`.agents/skills-local/`；
- 入口或评审口径：`AGENTS.md` 或对应 `CLAUDE-*.md`；
- 破坏性变更：`BREAKING-CHANGES.md`；
- 版本内容：`CHANGELOG.md`。

只沉淀能避免重复踩坑的规则，不写临时流水账。

## 10. 文档校验

修改任务路由或章节后运行：

```bash
python scripts/verify-ai-docs.py
```
