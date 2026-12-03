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
When 在“默认知识库”上传 README.md
Then 返回 documentId
And 默认知识库文档列表出现该文档
And 产品手册文档列表不出现该文档
And 切片数 > 0
```

## 2.1 多知识库

```text
Given 已登录
When 新建“产品手册”知识库
Then 知识库列表出现“产品手册”
And 可切换查看该库文档
And 上传的文档归属当前知识库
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
And 点击引用可展开原文切片
```

## 5. 业务工具

```text
Given 默认专家启用全部工具
When 提问“查询杭州一厂的订单”
Then 产生 tool 事件
And 回答包含订单信息

Given 模型请求写入/危险工具
When 用户未确认
Then 工具不执行
When 用户确认
Then 工具执行并返回结果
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

## 8. 角色权限

```text
Given 普通用户
When 新建知识库、上传/删除文档
Then 拒绝并提示仅配置管理员可执行

Given 普通用户
When 请求写入/危险工具
Then 工具不暴露或拒绝执行

Given 配置管理员
When 上传/删除文档
Then 允许

Given 配置管理员
When 请求写入/危险工具
Then 进入确认流程，确认后执行
```

## 9. 回答范围

```text
Given 使用 demo 登录（普通用户）
When 询问“用 Java 写一个快速排序”
Then 只返回企业范围拒绝话术
And 不展开通用回答

Given 使用 demo 登录
When 询问企业系统问题但知识库无依据
Then 说明“企业内部资料中没有找到依据”
And 不编造操作步骤

Given 使用 admin 登录（配置管理员）
When 询问“用 Java 写一个快速排序”
Then 返回正常的通用回答

Given 使用 admin 登录
When 询问企业系统操作问题
Then 仍优先依据知识库和工具
And 回答中的引用可回查
```

## 10. 联网检索

```text
Given AI_WEB_SEARCH_ENABLED=false
When admin 询问“杭州天气”
Then 不暴露 web_search
And 只能使用模型自身知识回答

Given AI_WEB_SEARCH_ENABLED=true、AI_WEB_SEARCH_PROVIDER=mock
When admin 询问“杭州天气”
Then 可触发 web_search 工具
And 回答中的 [W1] 对应 web_citations 返回的来源
And 点击来源可打开 URL

Given 联网检索已开启
When demo 登录并提问
Then 不暴露 web_search
And 企业范围规则不变

Given 检索词包含手机号或邮箱
When 调用 web_search
Then 外发检索词中的个人信息替换为占位符
And 工具结果正常返回

Given 模型输出 [W99]
When 服务端清洗回答
Then [W99] 被删除
And web_citations 只包含真实结果
```

## 11. 边界

- 问题 4001 字：拒绝；
- 文件 >10MB：拒绝；
- 历史超过 20 条：只取最近 20 条；
- 工具超过 6 轮：报错并结束。
