# 垂直切片验收用例

关联 PRD：`../prd/20261203-ai-learn-vertical-slice.md`

## 1. 登录

```text
Given 应用已启动
When 使用 demo / demo123 登录
Then 返回 token，/api/health 可匿名访问
```

## 2. 知识库上传

```text
Given 已登录
When 上传 README.md
Then 返回 documentId
And 文档列表出现该文档
And 切片数 > 0
```

## 3. 知识检索

```text
Given 文档已入库
When 检索“订单”
Then 返回至少一条引用
And 引用包含 K 编号、文档标题、片段内容
```

## 4. 对话与引用

```text
Given 模型已配置且知识库有操作手册
When 提问“新增订单怎么操作”
Then SSE 返回 delta
And 回答包含 [K编号]
And citations 事件中的编号可回查
```

## 5. 业务工具

```text
Given 默认专家启用全部只读工具
When 提问“查询杭州一厂的订单”
Then 产生 tool 事件
And 回答包含订单信息
```

## 6. 会话

```text
Given 已有一次对话
When 查看会话列表和历史
Then 可看到本人会话与消息
When 删除会话
Then 会话、消息、引用一并删除
```

## 7. 异常

```text
Given 模型未配置
When 发起对话
Then 返回 error 事件
And 不产生未结束的 SSE

Given 上传 .docx
Then 返回“仅支持 txt、md、pdf”
```

## 8. 边界

- 问题 4001 字：拒绝；
- 文件 >10MB：拒绝；
- 历史超过 20 条：只取最近 20 条；
- 工具超过 6 轮：报错并结束。
