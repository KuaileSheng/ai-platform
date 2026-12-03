# ai-learn 框架拆分任务规格

## 1. 任务类型

`business-integration` + `framework-backend`

## 2. 目标

把 `ai-learn` 中的通用 AI 能力抽取到 `ai-platform-parent`，`ai-learn` 改为依赖框架 Starter，并保持现有“知识库 + 对话 + 业务工具”功能不变。

## 3. 涉及仓库

| 仓库 | 改动 |
|---|---|
| `ai-platform-parent` | 新建 Maven 多模块、抽取通用代码、Starter |
| `ai-learn` | 依赖 Starter、删除已迁移代码、保留业务实现 |

## 4. 框架模块

```text
ai-platform-bom
ai-platform-ai/
  ai-ai-api
  ai-ai-core
  ai-ai-web
  ai-ai-spring-boot-starter
  ai-ai-test
```

## 5. 移入框架

- 模型、专家、引用、工具、请求等契约；
- 模型供应商、模型工厂、对话、画像、知识库、工具注册；
- 对话/知识库/专家/设置控制器与统一异常；
- 框架表 schema。

## 6. 留在 ai-learn

- 固定演示账号与内存 token；
- 当前用户适配；
- `CurrentTimeTool`、`DemoOrderTool`；
- 学习中心与报表实验；
- 静态页面与业务配置。

## 7. 契约变化

- 新增 `AiCurrentUserProvider`。
- 新增 `ai.platform.*` 配置。
- 框架控制器路径保持 `/api/**`，避免前端改动。
- 框架表迁移拆到 `classpath:db/ai-platform.sql`。

## 8. 验收

1. 框架 `mvn install` 通过；
2. `ai-learn` 依赖 Starter 后编译通过；
3. 登录、对话、知识库、工具调用功能不变；
4. ai-learn 不再包含已迁移通用类；
5. 类型/编译验证通过。

## 9. 风险

- Spring AI 版本与 Spring Boot 4.1.x 兼容；
- 认证通过 SPI 适配，避免框架依赖业务登录；
- schema 初始化顺序：框架表在前，业务表在后。
