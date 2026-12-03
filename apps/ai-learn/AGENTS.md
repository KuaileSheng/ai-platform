# ai-learn 业务仓入口

本仓是 AI Platform 的第一个业务垂直切片：知识库 + 对话 + 一个业务工具。

## 依赖关系

```text
ai-learn  ──依赖──>  ai-platform-parent
ai-learn/frontend  ──依赖──>  ai-platform-front
```

- 框架通用能力来自 `ai-ai-spring-boot-starter`；
- 前端通用请求与对话组件来自 `@ai-platform/request`、`@ai-platform/chat`；
- 本仓不复制框架源码；
- 框架版本由 `pom.xml` 的 `ai-platform.version` 固定。

## 本仓负责

- 固定演示账号与当前用户适配；
- 业务工具：`current_time`、`demo_orders`；
- 学习中心；
- 报表缓存实验；
- 静态页面；
- 业务 PRD 与规格。

## 本仓不负责

- 模型网关、对话编排、知识库、工具注册等通用能力；
- 框架表迁移；
- 原型页面（见 `ai-learn-prototype`）。

## 开发前

1. 读 `CLAUDE.md`；
2. 读 `docs/specs/` 中对应 PRD/规格；
3. 需要交互参考时看 `../ai-learn-prototype`；
4. 框架契约见 `../ai-platform-parent/docs/contracts/README.md`。

## 约束

- 新功能先有 PRD，再有规格，再开发；
- 原型只作交互参考，不替代 PRD；
- 不修改框架源码，只实现 SPI 或提交框架 MR；
- 业务表由本仓迁移维护；
- 提交前跑编译、测试、启动验证。
