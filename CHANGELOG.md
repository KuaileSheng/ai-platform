# Changelog

本文件记录每个版本的提交内容。版本号与 `VERSION`、Git 标签一致。

## [Unreleased]

## [0.6.0] - 2026-12-03

### Added

- 新增 `AiAnswerScope`：普通用户企业受限，配置管理员开放式回答。
- 系统提示词按范围区分：企业范围禁止通用知识兜底，开放范围允许模型自身知识回答。
- 工具暴露按范围收敛：企业范围只读，开放范围可用全部启用工具。
- `session` SSE 事件增加 `scope`。
- 增加 v0.6.0 规格说明。

### Changed

- `ProfileService.resolve` 增加回答范围参数。
- `ChatService.stream` 增加回答范围参数，由控制器按当前角色计算。
- 学习中心提示词预览支持可选 `scope`。

## [0.5.7] - 2026-12-03

### Added

- 增加按知识库检索 SQL 拼接回归测试。

## [0.5.6] - 2026-12-03

### Fixed

- 修复按知识库检索时 SQL 条件与 `order by` 之间缺少空格导致的语法错误。

## [0.5.5] - 2026-12-03

### Changed

- 同步 ai-learn `v0.5.0`（Vue 生产前端）状态。

## [0.5.4] - 2026-12-03

### Changed

- 同步 ai-learn `v0.4.1` 状态。

## [0.5.3] - 2026-12-03

### Fixed

- 修复虚拟线程中无法获取请求用户，导致写入工具确认记录归属错误的问题。
- 工具确认改用对话请求的显式用户名，避免依赖线程上下文。

## [0.5.2] - 2026-12-03

### Added

- 增加管理员守卫、工具确认、工具级别适配单元测试。
- 增加 `scripts/verify.sh` 本地/CI 基础验证脚本。

## [0.5.1] - 2026-12-03

### Changed

- 同步 ai-learn `v0.4.0` 状态。

## [0.5.0] - 2026-12-03

### Added

- 多知识库列表、新建、按库上传与按库检索。
- 对话请求增加 `knowledgeBaseId`。
- 写入/危险工具待确认流程与确认接口。
- 工具级别落库并参与确认判断。
- 引用原文内容随 citations 返回。
- 专家列表对普通用户开放，修改仍要求管理员。
- 增加 v0.5.0 规格说明。

## [0.4.1] - 2026-12-03

### Changed

- 同步 ai-learn `v0.3.1` 与原型 `proto-v0.3.0` 状态。

## [0.4.0] - 2026-12-03

### Added

- `AiCurrentUserProvider` 增加管理员判断。
- 增加 `AiAdminGuard` 与 403 访问拒绝。
- 知识库上传/删除、专家、供应商管理接口要求配置管理员。
- `AiToolLevel` 与工具风险级别。
- `ai_tool.level` 落库，普通用户只暴露只读工具。
- 增加 v0.4.0 规格说明。

## [0.3.2] - 2026-12-03

### Changed

- 同步业务仓 `ai-learn-v0.2.1` 与原型仓 `proto-v0.2.0` 状态。

## [0.3.1] - 2026-12-03

### Changed

- 更新工作区状态：`ai-learn` 已初始化 Git 并接入框架 0.3.0。

## [0.3.0] - 2026-12-03

### Added

- 建立 Maven 多模块：BOM、api、core、web、Starter、test。
- 从 ai-learn 迁移模型、对话、知识库、工具、专家与通用控制器。
- 增加 `AiCurrentUserProvider` 与 `AiTool` SPI。
- 增加 `ai.platform.*` 配置与 Starter 自动装配。
- 拆分框架表 schema 到 `classpath:db/ai-platform.sql`。
- `ai-learn` 改为依赖 Starter，保留认证、业务工具、学习中心与报表实验。
- 增加 `docs/specs/ai-platform-v0.3.0.md` 规格说明。

### Verified

- 框架 `mvn install` 通过；
- `ai-learn` 编译、测试、打包通过；
- 启动后 `/api/health`、登录、专家、知识库接口可用；
- 工具启动同步成功。

## [0.2.3] - 2026-12-03

### Changed

- 明确约束：原型只提供交互参考，不能替代 PRD。
- 原型交付必须确认业务仓已有 PRD 且覆盖业务规则、权限、数据和验收。
- 评审将“只有原型、缺少 PRD/规格”列为阻塞问题。
- PRD 模板增加“不能由原型替代”的声明。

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
