# ai-learn · Claude Code 入口

仓库规则以 `AGENTS.md` 为准。

## 读取顺序

1. `AGENTS.md`；
2. `docs/specs/README.md`；
3. 对应功能的 PRD 与规格；
4. 原型仓 `../ai-learn-prototype/specs/`（交互参考）；
5. 框架契约 `../ai-platform-parent/docs/contracts/README.md`。

## 当前结构

```text
src/main/java/com/learn/ai
├── auth/                演示账号、token、当前用户 SPI 适配
├── config/              业务配置
├── controller/          学习中心
├── tool/                业务工具
└── reportlab/           报表实验
```

## 规则

- 通用 AI 代码不复制进本仓；
- 业务工具实现框架 `AiTool`；
- 新功能先写 PRD 和规格；
- 原型不替代 PRD；
- 不修改框架源码；
- 不执行 git 提交、推送、发布，除非用户明确要求。
