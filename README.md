# ai-learn-prototype

`ai-learn` 的业务原型仓：用 mock 数据验证知识库、对话和业务工具的交互。

## 定位

- 只做交互与 mock；
- 不接真实接口、数据库、模型和密钥；
- 不作为生产实现；
- **不替代 PRD**；业务规则、权限、数据和验收由 `ai-learn/docs/specs/` 维护；
- 原型确认后输出 `specs/`，生产按 PRD + 规格实现。

## 技术栈

- Vue 3
- Vite
- Vue Router
- Pinia
- Ant Design Vue

## 启动

```bash
pnpm install
pnpm dev
```

默认地址：`http://localhost:5174`

## 目录

```text
src/pages/        页面
src/components/   原型组件
src/mock/         mock 数据与接口
src/router/       路由
src/styles/       样式
specs/            原型契约
screenshots/      评审截图
docs/             流程与未决问题
```

## 当前页面

| 路由 | 页面 | 说明 |
|---|---|---|
| `/chat` | 对话 | 流式输出、知识引用、工具调用展示 |
| `/knowledge` | 知识库 | 文档列表、上传、删除、检索结果 |
| `/tools` | 工具演示 | 业务工具触发与结果展示 |

## 约束

见 `AGENTS.md`、`CLAUDE.md`、`CLAUDE-PROTOTYPE.md`。
