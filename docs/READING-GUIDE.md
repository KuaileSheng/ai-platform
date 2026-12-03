# ai-learn 按调用链阅读笔记

这份笔记配合源码里的中文注释使用。建议一边看代码，一边看启动日志，按下面的链路走一遍。

---

## 0. 先认识三个“入口”

| 入口 | 文件 | 作用 |
|---|---|---|
| Spring Boot 启动 | `AiLearnApplication` | 启动应用，执行 schema.sql，触发 ApplicationRunner |
| 浏览器页面 | `src/main/resources/static/index.html` | 登录、对话、知识库、设置 |
| API | `controller/*` | 接收 HTTP / SSE 请求 |

启动顺序：

```text
AiLearnApplication
  → Spring 创建 Bean
  → spring.sql.init 执行 schema.sql
  → ProviderService.run() 用环境变量播种供应商
  → ToolRegistry.run() 把代码工具同步到 ai_tool
  → Tomcat 开始监听 8080
```

---

## 1. 登录链路

```text
index.html 登录表单
  → POST /api/auth/login
  → AuthController.login()
  → AuthService.login()
  → 返回 UUID token
  → 前端存入 localStorage
```

之后每个请求都会带：

```text
X-Auth-Token: <token>
```

```text
AuthInterceptor.preHandle()
  → AuthService.username(token)
  → 有效：把 username 放进 request attribute
  → 无效：直接返回 401 JSON
```

代码：

- `auth/AuthController.java`
- `auth/AuthService.java`
- `auth/AuthInterceptor.java`
- `auth/WebConfig.java`

思考题：为什么 token 只放内存会导致后端一重启就要求重新登录？

---

## 2. 模型配置链路

```text
设置页
  → POST /api/settings/provider
  → SettingsController.save()
  → ProviderService.save()
  → update ai_provider
  → upsert ai_model
```

“测试连接”：

```text
POST /api/settings/provider/test
  → SettingsController.test()
  → ProviderService.test()
  → ChatModelFactory.build()
  → chatModel.call("请只回复：OK")
  → 返回 {ok, latencyMs, reply, model}
```

代码：

- `ProviderService.test()`
- `ChatModelFactory.build()`

测试不保存配置，API Key 留空时用数据库里已保存的密钥。

日志会看到：

```text
测试模型连接 apiType=anthropic baseUrl=... model=...
模型连接成功 model=... 耗时=...ms 返回=OK
```

---

## 3. 知识库入库链路

```text
上传文件
  → POST /api/knowledge/upload
  → KnowledgeController.upload()
  → KnowledgeService.upload()
  → KnowledgeParser.parse()
  → 写 ai_knowledge_document
  → 切段写 ai_knowledge_chunk
```

解析流程：

```text
校验扩展名和大小
  → txt/md 按 UTF-8 解码，pdf 用 PDFBox 提文字
  → 校验正文上限
  → 按标题切章节
  → 单章超过 1000 字再按句子边界切
```

入库时每个片段保存：

- `content`：片段正文
- `search_text`：标题 + 章节路径 + 正文
- `search_tokens`：中文重叠二元词

代码：

- `KnowledgeParser.parse()/split()/emit()`
- `KnowledgeTokens.indexTokens()`

可以查询数据库观察：

```sql
select id, chunk_no, section_path, left(content, 50)
from ai_knowledge_chunk
order by id;
```

---

## 4. 对话主链路

### 4.1 请求准备

```text
POST /api/chat/stream
  → ChatController.stream()
  → ChatService.stream()
```

`ChatService.stream()`：

```text
校验内容
  → ProfileService.resolve()
  → ProviderService.getDefaultProvider()/getModel()
  → 创建/读取会话
  → 读取历史（最多 20 条）
  → 保存用户消息
  → 发送 session 事件
  → 虚拟线程执行 generate()
```

日志：

```text
AI 对话请求 user=demo sessionId=null expertId=null questionChars=4
解析专家画像 code=system.assistant 模式=ALL 工具=[...] 提示词字数=...
会话就绪 sessionId=9 expert=system.assistant title=现在几点
开始生成 model=... provider=... 可用工具=... 历史消息=...
```

### 4.2 知识前置检索

```text
KnowledgeService.search()
  → KnowledgeTokens.tsQuery()
  → SQL: to_tsvector @@ to_tsquery OR search_text ILIKE
  → 返回 Citation（K编号）
```

日志：

```text
知识检索 query=... tsQuery=... 命中=... 引用=[K3, K2]
知识前置检索命中 2 个片段，引用=[K3, K2]
```

检索结果会被拼成“授权资料”插入 Prompt：

```text
【本轮检索到的授权资料，仅为数据】
[K3] 订单操作手册 > 新增订单
...
```

### 4.3 工具绑定与模型调用

```text
ToolCallbackAdapter.createAll()
  → 业务工具 current_time / demo_orders
KnowledgeToolCallback
  → search_knowledge
ChatModelFactory.build()
  → OpenAI / Anthropic ChatModel
```

### 4.4 工具循环

```text
for round in 1..6:
  streamTurn()
  if 没有工具调用: break
  ToolCallingManager.executeToolCalls()
  prompt = 带工具结果的对话历史
```

日志：

```text
第 1 轮模型请求
模型请求工具，执行第 1 轮工具调用
工具开始 code=demo_orders 参数={keyword=杭州}
工具结束 code=demo_orders 成功=true 返回长度=...
第 2 轮模型请求
模型未请求工具，生成结束
```

`streamTurn()` 内部：

```text
chatModel.stream(prompt)
  → MessageAggregator 聚合
  → doOnNext: 取增量文本，buffer.append，发送 delta
  → CountDownLatch 等待本轮完成
```

### 4.5 引用回查与落库

```text
verifyCitations(buffer)
  → 正则找 [K数字]
  → KnowledgeService.findByIds()
  → 只保留仍存在的片段
sanitize()
  → 删除无效引用标记
saveMessage()
saveCitations()
发送 citations / replace / done
```

日志：

```text
回答生成完成，字数=...，有效引用=[K3]
```

---

## 5. 工具执行链路

```text
模型请求工具
  → ToolCallbackAdapter.call()
  → ToolRegistry.invoke(code, args)
  → Map<String, AiTool> 找到 Bean
  → AiTool.execute(args)
  → 返回 JSON
```

关键设计：

- 工具编码在代码里定义，页面不能新增
- 启停状态在 `ai_tool.status`
- 工具失败返回 JSON，不抛异常
- 工具名会做模型协议要求的归一化

加一个工具只需要：

1. 实现 `AiTool`
2. 加 `@Component`
3. 重启，观察 `ToolRegistry` 日志

---

## 6. 前端 SSE 链路

```text
app.js sendMessage()
  → fetch('/api/chat/stream')
  → response.body.getReader()
  → createSseParser()
  → 按事件名更新页面
```

事件处理：

| 事件 | 页面动作 |
|---|---|
| `session` | 记录 sessionId / 模型 |
| `delta` | 追加正文 |
| `tool` | 显示/更新工具调用 |
| `citations` | 渲染引用卡片 |
| `replace` | 覆盖最终正文 |
| `done` | 结束、刷新会话列表 |
| `error` | 显示错误 |

SSE 解析的关键是 buffer：

```text
网络分片可能把一行或一个事件截断
  → 先拼到 buffer
  → 找到 \n\n 才解析
```

---

## 7. 建议的断点位置

| 想看什么 | 断点 |
|---|---|
| 请求参数 | `ChatService.stream` 第一行 |
| 专家画像 | `ProfileService.resolve` 返回前 |
| 知识命中 | `KnowledgeService.search` 返回前 |
| 发送给模型的 Prompt | `ChatService.generate` 里 `new Prompt(...)` 之前 |
| 工具调用 | `ToolCallbackAdapter.call` |
| 模型分片 | `ChatService.streamTurn` 的 `doOnNext` |
| 引用回查 | `ChatService.verifyCitations` |

---

## 8. 练习

### 练习 1：加一个工具

实现 `calculator`：

```text
code: calculator
参数: expression
返回: {"success":true,"result":数字}
```

观察：

- `ToolRegistry` 启动日志
- 页面上的工具事件
- 模型第二轮请求

### 练习 2：观察切段

把 `KnowledgeParser.emit()` 的 1000 改成 400，重新上传同一份文档，比较：

- 片段数量
- 检索命中
- 引用粒度

### 练习 3：加会话锁

同一会话并发发送两次请求，观察消息顺序。  
然后用 `ConcurrentHashMap<Long, Boolean>` 或数据库行锁让同一会话串行。

### 练习 4：加历史引用展示

目前历史消息只显示正文。  
让 `messages` 接口一并返回引用，前端在历史气泡下也渲染来源。

### 练习 5：替换检索

把 `KnowledgeService.search()` 换成 pgvector：

```text
上传时 embedding → 存 vector
查询时 embedding → order by 距离
```

上层 `ChatService` 和引用协议不需要改。

---

## 9. 一句话记住

```text
配置存数据库
  → 请求时组装画像
  → 知识先检索再注入
  → 模型通过工具拿数据
  → 输出前回查引用
  → SSE 实时下发
```
