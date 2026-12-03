# Mock 接口

原型不接真实后端，以下为未来接口草案。

## 对话

```text
POST /ai/chat
Content-Type: text/event-stream

请求：{ "sessionId": "...", "message": "..." }
事件：delta / tool / citation / done / error
```

## 知识库

```text
GET    /ai/knowledge/documents
POST   /ai/knowledge/upload
DELETE /ai/knowledge/documents/{id}
```

## 工具

```text
GET  /ai/tools
POST /ai/tools/{name}/run
```

## 约束

- 原型只用本地 mock；
- 接口路径仅作为生产设计输入；
- 生产接口以业务仓契约为准。
