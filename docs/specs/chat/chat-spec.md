# 对话规格

## 1. 文档信息

| 项 | 内容 |
|---|---|
| 版本 | v0.5 |
| 状态 | 已确认 |
| 关联 PRD | `docs/specs/prd/20261203-ai-learn-vertical-slice.md` |
| 关联原型 | `ai-learn-prototype/specs/states.md` |

## 2. 范围

- SSE 流式对话；
- 会话列表、历史、删除；
- 知识引用、引用原文展开、工具调用事件；
- 检索范围：全部知识库或指定知识库；
- 普通用户只读工具；配置管理员可使用写入/危险工具；
- 普通用户企业范围问答，配置管理员开放式问答；
- 写入/危险工具人工确认；
- 会话按用户隔离。

不包含：附件、多模型自动路由、跨实例停止、消息编辑。

## 3. 接口

### 3.1 SSE 对话

```text
POST /api/chat/stream
Content-Type: application/json
Accept: text/event-stream
```

请求：

```json
{
  "sessionId": 123,
  "expertId": 1,
  "knowledgeBaseId": "base-default",
  "content": "新增订单怎么操作"
}
```

`sessionId` 为空表示新建会话；`expertId` 为空表示默认专家；`knowledgeBaseId` 为空表示全部知识库。

响应事件：

| event | data | 说明 |
|---|---|---|
| `session` | `sessionId,title,expertId,expertName,model,scope` | 会话就绪；`scope` 为 `ENTERPRISE` / `OPEN` |
| `delta` | `content` | 增量文本 |
| `tool` | `callId,toolCode,toolName,level,status,message` | 工具运行状态；写入/危险工具先 `pending_confirmation` |
| `citations` | `messageId,citations[]` | 有效知识引用，包含原文切片 |
| `web_citations` | `messageId,citations[]` | 本轮实际使用的联网来源，含 `id,title,url,snippet,publishedAt,site` |
| `replace` | `content` | 最终清洗后的完整回答 |
| `done` | `sessionId,messageId` | 正常结束 |
| `error` | `message` | 失败 |

### 3.2 会话

```text
GET    /api/chat/sessions
GET    /api/chat/sessions/{sessionId}/messages
DELETE /api/chat/sessions/{sessionId}
```

## 4. 字段

| 字段 | 类型 | 必填 | 规则 |
|---|---|---|---|
| sessionId | long | 否 | 为空新建 |
| expertId | long | 否 | 为空默认专家 |
| knowledgeBaseId | string | 否 | 为空全部知识库 |
| content | string | 是 | 1–4000 字 |
| role | string | 输出 | USER / ASSISTANT |
| modelName | string | 输出 | 实际模型 |
| citations | array | 输出 | 回查后的有效引用；含 `content` 供展开 |
| scope | string | 输出 | `ENTERPRISE`（普通用户）/ `OPEN`（配置管理员），服务端决定 |

### 4.1 回答范围

| 角色 | scope | 提示词规则 |
|---|---|---|
| 普通用户 | `ENTERPRISE` | 只回答企业系统相关问题；必须有资料或工具依据；范围外固定拒绝 |
| 配置管理员 | `OPEN` | 可开放式回答；通用问题可用模型自身知识；企业问题仍优先资料与工具 |

### 4.2 联网检索

- 由 `ai.platform.web-search.enabled=true` 开启，默认关闭；
- 仅 `OPEN` 范围暴露 `web_search` 工具；
- 供应商：`bocha`（生产）/ `mock`（本地联调）；
- 回答使用 `[W数字]` 引用，服务端按本轮真实检索结果清洗；
- 检索失败不阻断对话，工具返回 `success=false`；
- `web_citations` 只在存在有效联网引用时下发。

## 5. 状态机

```text
新建会话
  → 保存用户消息
  → 前置知识检索
  → 模型流式生成
  → 有工具调用 → 执行 → 继续生成
  → 无工具调用 → 引用回查 → 保存助手消息 → done
  → 异常 → 保存错误摘要 → error
```

限制：

- 历史最多 20 条；
- 工具最多 6 轮；
- 单轮超时 180 秒；
- 问题最多 4000 字。

## 6. 错误码

| 场景 | 响应 |
|---|---|
| 空问题 / 超长 | 400 `error` |
| 会话不存在或不属于当前用户 | 400 `error` |
| 专家不存在/停用 | 400 `error` |
| 模型未配置 | SSE `error` |
| 模型超时/失败 | SSE `error` |
| 工具失败 | 不中断，工具返回 `success=false` |
| 写入/危险工具未确认 | 不执行，等待确认 |
| 用户取消确认 | 不执行，不变更数据 |
| 普通用户请求写入/危险工具 | 拒绝，提示仅配置管理员可用 |
| 普通用户询问企业范围外问题 | 固定拒绝话术，不展开回答 |
| 普通用户企业问题无资料依据 | 说明“企业内部资料中没有找到依据” |

## 7. 数据

- `ai_chat_session`
- `ai_chat_message`
- `ai_chat_citation`

## 8. 验收映射

| PRD 验收 | 规格实现点 |
|---|---|
| 流式输出 | `delta` 事件 |
| 引用可回查 | `verifyCitations` + `citations` 事件 |
| 引用展开原文 | `citations[].content` |
| 工具人工确认 | `tool` 事件的 `pending_confirmation` 状态 |
| 会话续聊 | 历史加载 + `sessionId` |
| 失败可读 | `error` 事件 + 错误摘要落库 |
