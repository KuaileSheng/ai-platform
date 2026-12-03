# ADR-0002：多仓、多角色与成熟任务流水线

- 状态：已接受
- 日期：2026-12-03

## 背景

AI Platform 的目标不是单仓 Demo，而是服务多个业务仓、多个开发角色和稳定的 AI 研发流水线。如果初始化时只放少量入口文件，后续会出现：

- 各仓规则不一致；
- 角色边界模糊；
- 任务上下文失控；
- 契约和版本漂移；
- 评审标准不统一。

## 决策

初始化时一次性建立以下基础约束：

1. 跨工具入口：`AGENTS.md`；
2. 工具入口：`CLAUDE.md`；
3. 角色规范：后端、前端、AI 能力、评审；
4. 任务路由：`docs/ai/task-routing.json` + 上下文生成脚本；
5. 多仓状态：`docs/ai/workspace-state.md`；
6. 契约规则：`docs/contracts/README.md`；
7. 版本与破坏性变更：`VERSION`、`CHANGELOG.md`、`BREAKING-CHANGES.md`；
8. 安全与贡献：`SECURITY.md`、`CONTRIBUTING.md`；
9. Skills 与子 Agent 目录；
10. 文档校验脚本。

## 结果

- 新业务仓接入时有统一路径；
- 多角色可以按文档分工；
- 任务上下文可按类型裁剪；
- 契约、版本、安全从第一天就有约束；
- 初期文档维护成本增加，但避免后期规则重构。
