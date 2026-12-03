# Changelog

本文件记录每个版本的提交内容。版本号与 `VERSION`、Git 标签一致。

## [Unreleased]

## [0.2.2] - 2026-12-03

### Added

- 增加 PRD、规格说明、ADR 三份统一模板。
- 增加模板使用说明与存放位置约定。
- 文档任务路由纳入模板索引。

## [0.2.1] - 2026-12-03

### Added

- 增加原型仓规范 `CLAUDE-PROTOTYPE.md`。
- 增加原型仓创建、契约、评审、交付流程。
- 增加 `prototype` 任务路由与 `prototype-dev` 子 Agent。
- 工作区状态纳入 `ai-learn-prototype`。

## [0.2.0] - 2026-12-03

### Added

- 建立多仓、多角色、成熟任务流水线的完整基础约束。
- 增加后端、前端、AI 能力、评审四类角色规范。
- 增加任务路由、上下文生成脚本和文档校验脚本。
- 增加多仓工作区状态、运行手册、上手路径。
- 增加契约、安全、贡献、方案文档规范。
- 增加需求分析、后端、前端、AI 能力、评审五个子 Agent 和三阶段任务流水线。
- 增加 AI Platform 工作流与版本发布 Skills。

## [0.1.2] - 2026-12-03

### Added

- 增加 `BREAKING-CHANGES.md`，记录影响业务仓升级的破坏性变更。
- 增加 `.editorconfig` 与 `.gitattributes`，统一缩进、编码和换行。
- 建立 `.agents/skills/` 与 `.agents/skills-local/` 目录及说明，约定公共与项目专属 Skills 的边界。

## [0.1.1] - 2026-12-03

### Added

- 增加 `CLAUDE.md`，作为 Claude Code 的工具侧入口，指向 `AGENTS.md` 与版本文档。

## [0.1.0] - 2026-12-03

### Added

- 初始化 `ai-platform-parent` 本地仓库。
- 确定框架仓与业务仓的拆分边界。
- 确定 `ai-learn` 作为第一个业务垂直切片：知识库 + 对话 + 一个业务工具。
- 增加版本记录规范、ADR 和 AI 研发约定。
