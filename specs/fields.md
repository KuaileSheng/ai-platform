# 字段与类型

## 当前用户

| 字段 | 类型 | 说明 |
|---|---|---|
| role | `USER` / `ADMIN` | 普通用户 / 配置管理员 |

## 消息

| 字段 | 类型 | 说明 |
|---|---|---|
| role | `user` / `assistant` | 消息角色 |
| content | string | 文本内容 |
| citations | Citation[] | 知识引用 |
| toolCall | ToolCall | 工具调用摘要 |
| confirmed | boolean | 写入工具是否已确认 |

## 引用

| 字段 | 类型 | 说明 |
|---|---|---|
| id | string | K 编号 |
| title | string | 文档标题 |
| sectionPath | string | 章节路径 |
| snippet | string | 摘要 |
| content | string | 原文切片 |

## 知识库

| 字段 | 类型 | 说明 |
|---|---|---|
| id | string | 知识库 ID |
| name | string | 名称 |
| defaultFlag | boolean | 是否默认库 |

## 知识库文档

| 字段 | 类型 | 说明 |
|---|---|---|
| id | string | 文档 ID |
| baseId | string | 所属知识库 |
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
| requiresConfirmation | boolean | 是否需要人工确认 |
