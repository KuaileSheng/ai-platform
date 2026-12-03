# ai-learn

从 0 到 1 学习企业 AI 助手：**专家画像、多知识库检索、工具调用与人工确认、SSE 流式输出、引用回填与原文展开**。

这个项目把 `platform-parent` 里的 AI 模块拆成可独立运行的版本，去掉了租户、Sa-Token、Dubbo、MyBatis/AutoTable、文件服务等企业外壳，只保留最值得学习的核心链路。

## 技术栈

- JDK 25
- Spring Boot 4.1.2
- Spring AI 2.0.2（OpenAI 兼容 / Anthropic）
- PostgreSQL 18（全文检索，不依赖向量库）
- 原生 HTML/CSS/JS + SSE

## 一、启动

### 1. 准备数据库

```bash
createdb ai_learn
```

默认连接：

```text
jdbc:postgresql://127.0.0.1:5432/ai_learn
用户名：postgres
密码：postgres
```

如果本地密码不同，用环境变量覆盖：

```bash
export AI_LEARN_DB_URL=jdbc:postgresql://127.0.0.1:5432/ai_learn
export AI_LEARN_DB_USERNAME=postgres
export AI_LEARN_DB_PASSWORD=你的密码
```

启动时 `schema.sql` 会自动建表并写入默认专家、默认知识库。

### 2. 配置模型

两种方式任选：

**方式 A：环境变量**

```bash
export AI_API_TYPE=openai
export AI_BASE_URL=https://api.openai.com
export AI_API_KEY=sk-xxx
export AI_MODEL=gpt-4o-mini
```

**方式 B：启动后进页面「设置」**

打开 http://localhost:8080 登录：

- 普通用户：`demo / demo123`
- 配置管理员：`admin / admin123`

配置管理员可在「设置」里填供应商、Base URL、API Key、模型。

支持 OpenAI 兼容接口（通义、DeepSeek、Ollama 等）和 Anthropic。

### 3. 启动

```bash
mvn -DskipTests package
java -jar target/ai-learn-0.0.1-SNAPSHOT.jar
```

打开 http://localhost:8080 。

### 测试模型是否配置成功

在「设置」页填好供应商、Base URL、API Key 和模型后，点 **测试连接**：

- 用当前表单值发一次最小模型调用，**不会保存配置**；
- 成功会显示模型名、耗时和模型返回的 `OK`；
- 失败会显示接口返回的错误，例如 401、404、连接超时。

也可以直接调接口：

```bash
POST /api/settings/provider/test
```

### 没有 API Key 时

项目自带一个 Mock OpenAI 服务，用来验证流式输出、工具循环和知识引用：

```bash
node scripts/mock-openai.mjs
```

然后在页面「设置」里填：

```text
Base URL: http://localhost:9002
模型标识: mock
API Key: test
```

它会对“现在几点”“查询订单”“新增订单怎么操作”分别触发不同工具。

## 二、5 分钟体验

1. 登录：普通用户 `demo / demo123`，配置管理员 `admin / admin123`
2. 设置：填一个 OpenAI 兼容接口
3. 知识库：上传 `README.md` 或任意操作手册（txt/md/pdf）
4. 对话：
   - `现在几点？` → 模型调用 `current_time`
   - `查询杭州一厂的订单` → 模型调用 `demo_orders`
   - `新增订单怎么操作？` → 模型调用 `search_knowledge`，回答带 `[K编号]`

右上角的「模型」标签会显示本轮实际使用的模型。

## 三、代码地图

> v0.3.0 起，通用 AI 能力已迁移到 `backend/`，本目录只保留业务适配、工具、学习中心和报表实验。

配套阅读笔记：[docs/READING-GUIDE.md](docs/READING-GUIDE.md)，按调用链讲一遍并给出断点和练习。

```text
src/main/java/com/learn/ai
├── AiLearnApplication.java     业务应用启动
├── auth/                       固定演示账号、内存 token、当前用户 SPI 适配
├── config/AppProperties.java   业务配置（演示账号、token）
├── controller/LearningController  学习中心接口
├── tool/
│   ├── CurrentTimeTool         示例工具
│   └── DemoOrderTool           业务工具
└── reportlab/                  报表缓存实验台
```

通用能力来自框架：

```text
backend/
├── ai-platform-ai/ai-ai-api                   AiTool、AiCurrentUserProvider、契约
├── ai-platform-ai/ai-ai-core                  模型、对话、知识库、工具运行时
├── ai-platform-ai/ai-ai-web                   /api/chat、/api/knowledge、/api/experts、/api/settings
└── ai-platform-ai/ai-ai-spring-boot-starter   自动装配
```

生产前端：

```text
frontend/                Vue 3 + Vite 生产页面
├─ src/pages/            登录、对话、知识库、设置
├─ src/api/              请求与 SSE
├─ src/stores/           登录态与角色
└─ src/router/           路由与权限守卫
```

启动：

```bash
cd frontend
pnpm install
pnpm dev
```

原型前端：

```text
src/main/resources/static/
├── index.html          登录、对话、知识库、设置
├── app.js              SSE 解析与页面状态
├── style.css
├── learning.html       可视化学习路径
├── learning.js         路线图、章节案例和进度
├── learning.css        学习中心样式
└── learning-path.json  5 个阶段、17 个章节的课程内容
```

## 四、一次对话发生了什么

```text
浏览器 POST /api/chat/stream
  → ChatController 创建 SseEmitter
  → ChatService.stream
      1. 校验内容
      2. ProfileService.resolve：专家提示词 + 可用工具
      3. ProviderService：供应商 + 模型
      4. 创建/读取会话，保存用户消息
      5. 发送 session 事件
      6. 虚拟线程执行 generate
          6.1 知识前置检索
          6.2 构建工具回调（业务工具 + search_knowledge）
          6.3 ChatModelFactory 构建模型
          6.4 拼 Prompt：系统提示词 + 历史 + 授权资料 + 用户问题
          6.5 最多 6 轮工具循环
          6.6 回查引用，保存回答
      7. 发送 citations / replace / done
```

SSE 事件：

| 事件 | 含义 |
|---|---|
| `session` | 会话 ID、标题、专家、模型 |
| `delta` | 正文增量 |
| `tool` | 工具调用 running/success/failed |
| `citations` | 本轮有效引用 |
| `replace` | 覆盖为校验后的最终正文 |
| `done` | 生成结束 |
| `error` | 生成失败 |

## 五、数据库表

| 表 | 作用 |
|---|---|
| `ai_provider` / `ai_model` | 模型供应商和模型 |
| `ai_expert` / `ai_expert_tool` | 专家画像和工具绑定 |
| `ai_tool` | 代码注册的工具 |
| `ai_knowledge_base` / `document` / `chunk` | 知识库、文档、片段 |
| `ai_chat_session` / `message` | 会话和消息 |
| `ai_chat_citation` | 回答引用了哪些片段 |

另有报表缓存实验台 schema `report_lab`（与 AI 表隔离），见下文。

## 六、报表缓存实验台（report-lab）

用最小系统复刻「报工事实 → outbox 事件 → 增量消费者 → 日聚合底稿 → 分区维护 → 回填对账」链路：

- 页面：<http://localhost:8080/report-lab.html>
- 接口：`/lab/**`（不经过登录拦截器，可直接 curl）
- 表：`report_lab.reporting_work` / `fact_change_event` / `production_output_daily` / `employee_output_daily` 等

完整实验步骤见 [docs/REPORT-CACHE-LAB.md](docs/REPORT-CACHE-LAB.md)，涵盖：

1. 一条报工如何变成事件与聚合
2. 暂停消费者观察积压
3. 修改/删除 = 正负增量、归零删行
4. 工序键缺失 → 重算任务
5. 分区查看与手动补齐
6. 覆盖式历史回填
7. 多实例并发消费

## 七、和原平台 AI 模块的对应关系

| 学习版 | 原平台 |
|---|---|
| `ChatService` | `AiChatServiceImpl` |
| `ProfileService` | `AiChatProfileService` |
| `ProviderService` + `ChatModelFactory` | `AiLlmProviderService` + `AiLlmChatModelFactory` |
| `ToolRegistry` + `ToolCallbackAdapter` | `AiToolServiceImpl` + `AiChatToolCallback` + `AiToolInvoker` |
| `KnowledgeService` + `KnowledgeParser` | `AiKnowledgeAccessService` + `AiKnowledgeProcessingService` + `AiKnowledgeParser` |
| `KnowledgeToolCallback` | `AiChatKnowledgeTurn` |
| 内存 token | Sa-Token + 租户 |
| 单库单表 | 版本、任务租约、发布范围、专家授权 |

刻意没搬的部分：多租户、权限码、Redis 会话锁、跨实例停止、附件多模态、专家自动路由、技能 ZIP、能力橱窗、向量检索、MCP 运行时。

## 八、加一个工具

1. 实现 `AiTool`：

```java
@Component
public class WeatherTool implements AiTool {
    public String code() { return "weather"; }
    public String name() { return "天气查询"; }
    public String description() { return "查询城市天气"; }
    public String inputSchema() {
        return """
            {"type":"object","properties":{"city":{"type":"string"}},"required":["city"]}
            """;
    }
    public String execute(Map<String, Object> args) {
        return "{\"success\":true,\"weather\":\"晴\"}";
    }
}
```

2. 重启应用，`ToolRegistry` 会自动写入 `ai_tool`。
3. 默认专家是 `ALL` 模式，新工具自动可用；也可以在 `ai_expert_tool` 里改成白名单。

## 九、常见问题

**聊天返回“未配置模型”**  
去「设置」保存供应商和模型，或设置 `AI_API_KEY` 环境变量。

**知识检索没有命中**  
中文没有空格，检索用的是重叠二元词。试试更短的关键词，例如“新增 订单”，而不是整句。

**上传 PDF 报“未提取到文字”**  
扫描件没有文字层，当前不支持 OCR。

**改了 Prompt 没生效**  
每轮对话都会重新读取专家配置；保存后直接发下一条消息即可。

## 十、可视化学习路径

打开 <http://localhost:8080/learning.html>，或在对话页右上角点「学习路径」。

学习中心把从 Java 后端转型大模型应用的路线拆成 **5 个阶段、17 个章节**，每章都包含：

- 学习目标与核心概念
- **可运行的动手案例**（直接调用本项目的对话、知识库、工具和 SSE 接口）
- 代码导览（应该读哪个文件、看什么）
- 章节自测（单选即时判分，全部答对自动标记完成）

| 阶段 | 章节 | 主要案例 |
| --- | --- | --- |
| 1. LLM 基础与 Prompt | 1.1–1.3 | SSE 事件观察、系统提示词拆解、结构化输出 |
| 2. RAG 知识库 | 2.1–2.4 | 上传与切分、中文检索、引用回填、RAG 迷你评测 |
| 3. 工具与 Agent | 3.1–3.4 | 工具注册与执行、工具循环、失败兜底、MCP 配置校验 |
| 4. 工程化与上线 | 4.1–4.4 | SSE 协议、并发提问、延迟与成本、提示注入与权限 |
| 5. 微调与推理（选修） | 5.1–5.2 | 微调决策器、chat-jsonl 样例生成 |

### 使用说明

- 进度保存在浏览器 `localStorage`，不写数据库；侧边栏可重置。
- 对话类案例需要先配置真实模型，或启动 Mock：

  ```bash
  node scripts/mock-openai.mjs
  ```

  然后在「设置」里把 Base URL 指向 `http://localhost:9002`，模型填 `mock`。
- 知识类案例可以先点 2.1 的「生成示例文档」，无需自己准备文件。
- 新增或修改课程内容编辑 `src/main/resources/static/learning-path.json`；新增案例类型在 `learning.js` 的 `caseRenderers` 中注册。

### 学习接口

| 接口 | 用途 |
| --- | --- |
| `GET /api/learning/overview` | 专家、工具、知识库规模、模型配置快照 |
| `POST /api/learning/prompt-preview` | 复用 `ProfileService` 预览最终系统提示词和可用工具 |
| `POST /api/learning/tools/invoke` | 直接执行已注册工具，观察成功和失败形态 |
| `GET /api/learning/finetune-sample` | 从知识片段生成 chat-jsonl 格式样例 |

> 这些接口只服务本地学习，不改变原有对话和知识库行为；`/api/learning/**` 同样需要登录。
