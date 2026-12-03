# Mock 接口

原型不接真实后端，以下为未来接口草案。

## 对话

```text
POST /ai/chat
Content-Type: text/event-stream

请求：{ "sessionId": "...", "knowledgeBaseId": "...", "message": "..." }
事件：delta / tool / citation / done / error
```

写入/危险工具事件：

```json
{
  "toolCode": "update_order_status",
  "level": "WRITE",
  "requiresConfirmation": true,
  "status": "pending_confirmation"
}
```

## 知识库

```text
GET    /ai/knowledge/bases
POST   /ai/knowledge/bases
GET    /ai/knowledge/bases/{id}/documents
POST   /ai/knowledge/bases/{id}/upload
DELETE /ai/knowledge/documents/{id}
```

## 工具

```text
GET  /ai/tools
POST /ai/tools/{name}/run
```

## 权限

```text
GET  /ai/knowledge/**        普通用户 / 配置管理员
POST /ai/knowledge/bases     配置管理员
POST /ai/knowledge/upload    配置管理员
DELETE /ai/knowledge/**      配置管理员
POST /ai/tools/{name}/run    只读：所有用户；写入/危险：配置管理员
```

无权限返回 `403`：

```json
{ "error": "仅配置管理员可执行该操作" }
```

## 约束

- 原型只用本地 mock；
- 接口路径仅作为生产设计输入；
- 生产接口以业务仓契约为准；
- 写入/危险工具必须人工确认。
