# ai-platform v0.5.0 规格说明

## 1. 范围

在 v0.4.0 角色权限基础上补齐：

- 多知识库；
- 按知识库上传与检索；
- 工具级别确认流程；
- 引用原文返回。

## 2. 多知识库

接口：

```text
GET  /api/knowledge/bases                      普通用户 / 配置管理员
POST /api/knowledge/bases                      配置管理员
GET  /api/knowledge/bases/{baseId}/documents   普通用户 / 配置管理员
POST /api/knowledge/bases/{baseId}/upload      配置管理员
```

兼容旧入口：

```text
POST /api/knowledge/upload      上传到默认知识库
GET  /api/knowledge/documents   全部文档
```

检索：

```json
{ "query": "订单", "baseId": 1 }
```

`baseId` 为空表示全部知识库。

## 3. 对话知识库范围

```json
{
  "sessionId": 123,
  "expertId": 1,
  "knowledgeBaseId": 1,
  "content": "新增订单怎么操作"
}
```

`knowledgeBaseId` 为空表示全部知识库。

## 4. 工具确认

模型触发 `WRITE`/`DANGER` 工具时：

1. 不直接执行；
2. 登记待确认记录，返回 `confirmationId`；
3. SSE `tool` 事件状态为 `pending_confirmation`；
4. 管理员调用确认接口后执行。

确认接口：

```text
POST /api/chat/tools/{confirmationId}/confirm
{ "approved": true }
```

- `approved=true`：执行并返回结果；
- `approved=false`：取消，不执行；
- 非管理员返回 403；
- 确认有效期 10 分钟；
- 确认人必须与发起人一致。

## 5. 引用原文

`citations` 事件中的每条引用包含 `content`，前端点击引用可展开原文切片。

## 6. 验收

1. 普通用户可看知识库列表与文档，但不能新建/上传/删除；
2. 管理员可新建知识库并上传；
3. 对话可按知识库范围检索；
4. 普通用户只暴露只读工具；
5. 管理员触发写入工具时进入待确认，确认后执行；
6. 引用可展开原文。
