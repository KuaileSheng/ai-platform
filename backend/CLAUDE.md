# AI Platform Backend · Claude Code 入口

本文件只放 Claude Code 的工具侧约定；仓库规则以 `AGENTS.md` 为准。

## 读取顺序

1. `AGENTS.md`：工作区、角色、契约、提交、版本、安全。
2. `docs/ai/README.md`：任务路由与上下文生成。
3. `docs/ai/workspace-state.md`：当前仓库、分支、版本快照。
4. `docs/templates/README.md`：PRD、规格说明、ADR 模板。
5. 按任务读专项文档：
   - `CLAUDE-BACKEND.md`
   - `CLAUDE-FRONTEND.md`
   - `CLAUDE-AI.md`
   - `CLAUDE-PROTOTYPE.md`
   - `CLAUDE-REVIEW.md`

## 任务开始前

```bash
python scripts/build-ai-context.py --list-tasks
python scripts/build-ai-context.py --task <task>
```

只读任务路由指定的内容，不整份加载长文档。

## 仓库边界

- 这是框架后端，只放通用能力。
- 不引入具体业务包名、业务表名、业务工具名。
- 业务实现放在 `apps/ai-learn/`。
- 依赖方向只能是业务 → 框架。

## 修改约定

- 新能力优先做成 Starter、SPI 或可复用包。
- 契约变化必须同步文档、`CHANGELOG.md` 和必要的 `BREAKING-CHANGES.md`。
- 数据库迁移只维护框架自身表。
- 不直接修改 `apps/ai-learn/` 代码，除非任务明确要求。
- 不执行 git 提交、推送、发布，除非用户明确要求。

## 多角色

- 需求分析：先产出任务规格和验收标准。
- 开发：按后端、前端、AI 能力分别读取角色文档。
- 原型：`CLAUDE-PROTOTYPE.md`，只做交互与 mock，不接生产接口。
- 评审：`CLAUDE-REVIEW.md`，确定性检查优先。
- 发布：`docs/versioning.md`。

## 当前状态

见 `docs/ai/workspace-state.md` 与 `VERSION`。
