# 前端开发规范（Vue）

适用于框架仓 Vue 复用包与示例页面。

## 1. 技术基线

| 项 | 约定 |
|---|---|
| Vue | 3.x，Composition API，`<script setup>` |
| 构建 | Vite |
| 组件库 | Ant Design Vue / 项目既有组件体系 |
| 包管理 | pnpm workspace |
| 请求 | 统一 request 客户端，支持 SSE |
| 类型 | 后端 OpenAPI 生成，不手写重复类型 |

## 2. 包结构

```text
packages/
├─ ai-request/           # 请求、SSE、错误处理
├─ ai-chat/              # 对话与流式输出
├─ ai-agent-console/     # Agent 运行与审批
├─ ai-prompt-admin/      # Prompt 管理
├─ ai-knowledge-admin/   # 知识库管理
├─ ai-eval-dashboard/    # 评测看板
└─ ai-ui/                # 通用组件与主题
```

规则：

- 业务页面只组合包，不复制包源码；
- 包只依赖框架内包和基础 UI，不依赖业务仓；
- 每个包必须有 `package.json`、入口导出、类型声明和最小测试；
- 新增公共组件前先检查现有包。

## 3. 请求与 SSE

- 统一使用 `ai-request`，页面不直接拼 URL；
- SSE 必须处理：正常结束、网络中断、服务端错误、用户取消；
- 流式消息要区分增量内容和最终消息；
- 请求头统一注入语言、租户、认证信息；
- 不在前端保存模型密钥。

## 4. 类型与契约

- 后端契约是单一来源；
- 前端类型由 OpenAPI/JSON Schema 生成；
- 契约变化时同步重新生成并提交产物；
- 不使用 `any` 绕过契约；
- 类型文件变更必须能通过 `typecheck`。

## 5. 页面与组件

- 页面骨架由生成器生成；
- 列表、表单、详情优先使用框架模板；
- 组件必须有明确的 Props、Emits、插槽和边界；
- 文案统一走 i18n key，不在模板硬编码多语言分支；
- 危险操作使用二次确认。

## 6. 测试

必须覆盖：

- 工具函数与组合式函数；
- 关键组件渲染与交互；
- SSE 解析与错误分支；
- 契约测试：包导出、权限、路由、i18n key 完整；
- 类型检查。

常用命令（包建立后生效）：

```bash
pnpm typecheck
pnpm test
```

## 7. 禁止事项

- 在框架包中写具体业务逻辑；
- 从业务仓反向引用；
- 复制其他包的组件实现；
- 手写后端 DTO 类型；
- 在浏览器保存模型 API Key。
