# AI Platform Backend

可复用的企业 AI 应用框架后端，目标是为 Java/Spring + Vue 业务项目提供统一的 AI 能力底座。

## 定位

- 框架目录只放通用能力，不放具体业务规则。
- 业务实现放在 Monorepo 的 `apps/ai-learn/`，通过 Starter 使用本框架。
- 依赖方向单向：业务 → 框架，框架不依赖任何业务。

## Monorepo 组件

| 目录 | 职责 |
|---|---|
| `backend/` | 通用 AI 能力、基础 Starter、生成器、Skills、契约与测试套件 |
| `frontend/` | 通用请求、SSE、消息与引用组件 |
| `apps/ai-learn/` | 第一个业务垂直切片：知识库 + 对话 + 业务工具 |
| `prototype/` | 交互原型、mock 与页面规格 |

## 第一个垂直切片

`apps/ai-learn` 接入后应完整跑通：

1. 上传文档到知识库，按段落检索并返回引用；
2. 对话使用 SSE 流式输出；
3. 模型按需调用业务工具，例如查询演示订单；
4. 业务仓只保留认证适配、业务工具、业务页面和业务表。

## 规划中的模块

```text
backend/
├─ ai-platform-bom/                 # 统一依赖版本
├─ ai-platform-ai/
│  ├─ ai-ai-api/                    # 契约：工具、用户上下文、DTO
│  ├─ ai-ai-core/                   # 模型、对话、知识库、工具运行时
│  ├─ ai-ai-web/                    # 通用 HTTP / SSE 接口
│  ├─ ai-ai-spring-boot-starter/    # 自动装配与默认配置
│  └─ ai-ai-test/                   # 模型 Mock、契约测试基类
├─ ai-platform-skills/              # AI 研发 Skills
├─ ai-platform-archetype/           # 项目与模块生成器
├─ docs/                            # 架构、ADR、版本与接入文档
└─ examples/                        # 最小示例
```

## 版本记录

- `VERSION`：当前版本号；
- `CHANGELOG.md`：每个版本提交的内容；
- Git 标签：`vX.Y.Z`，与 `VERSION` 一致；
- 发布规则见 [docs/versioning.md](docs/versioning.md)。

## 当前状态

- `v0.3.0`：可运行的后端最小框架；
- Maven 多模块、BOM、Starter、模型/对话/知识库/工具运行时已落地；
- `ai-learn` 已依赖 Starter，保留认证、业务工具、学习中心与报表实验；
- Vue 复用包、生产 PRD/specs 为下一阶段。

## 相关文档

- [架构与边界](docs/architecture.md)
- [版本管理](docs/versioning.md)
- [契约规则](docs/contracts/README.md)
- [文档模板](docs/templates/README.md)
- [PRD 模板](docs/templates/PRD-TEMPLATE.md)
- [规格说明模板](docs/templates/SPEC-TEMPLATE.md)
- [ADR 模板](docs/templates/ADR-TEMPLATE.md)
- [任务路由](docs/ai/README.md)
- [运行手册](docs/ai/runbook.md)
- [工作区状态](docs/ai/workspace-state.md)
- [原型仓规范](CLAUDE-PROTOTYPE.md)
- [原型仓创建与交付](docs/prototype/README.md)
- [安全约定](SECURITY.md)
- [贡献约定](CONTRIBUTING.md)
- [ADR-0001 框架仓与业务仓拆分](docs/adr/0001-framework-business-boundary.md)
- [ADR-0002 多仓多角色流水线](docs/adr/0002-multi-repo-multi-role-pipeline.md)
- [AI 研发约定](AGENTS.md)
