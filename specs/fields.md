# 字段与类型

## 消息

| 字段 | 类型 | 说明 |
|---|---|---|
| role | `user` / `assistant` | 消息角色 |
| content | string | 文本内容 |
| citations | Citation[] | 知识引用 |
| toolCall | ToolCall | 工具调用摘要 |

## 知识库文档

| 字段 | 类型 | 说明 |
|---|---|---|
| id | string | 文档 ID |
| title | string | 标题 |
| fileName | string | 文件名 |
| chunkCount | number | 切片数 |
| status | READY/PARSING/FAILED | 解析状态 |
| updatedAt | string | 更新时间 |

## 工具

| 字段 | 类型 | 说明 |
|---|---|---|
| name | string | 工具编码 |
| title | string | 展示名 |
| description | string | 描述 |
| level | READ/WRITE/DANGER | 风险级别 |
