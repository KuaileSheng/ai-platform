# ai-learn 生产前端

Vue 3 + Vite + Ant Design Vue 的 ai-learn 生产页面。

## 启动

```bash
cd frontend
pnpm install
pnpm dev
```

默认地址：`http://localhost:5175`

后端代理目标由 `.env.development` 控制：

```text
VITE_API_TARGET=http://localhost:8080
```

如果后端不是 8080，修改该值后重启 Vite。

## 页面

| 路由 | 页面 | 权限 |
|---|---|---|
| `/login` | 登录 | 匿名 |
| `/chat` | 对话、SSE、引用展开、工具确认 | 登录用户 |
| `/knowledge` | 多知识库、文档、检索 | 登录用户；维护操作仅管理员 |
| `/settings` | 模型供应商、专家 | 配置管理员 |

## 账号

- 普通用户：`demo / demo123`
- 配置管理员：`admin / admin123`

## 验证

```bash
pnpm typecheck
pnpm build
```
