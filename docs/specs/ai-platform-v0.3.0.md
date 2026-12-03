# ai-platform v0.3.0 规格说明

## 1. 范围

本版本交付可运行的后端最小框架：

- Maven 多模块与 BOM；
- 模型供应商、对话、知识库、工具运行时；
- 通用 HTTP/SSE 接口；
- Spring Boot Starter；
- `ai-learn` 作为第一个业务消费方。

不包含：

- Vue 复用包；
- 向量库；
- 多租户与生产级权限；
- 异步知识解析；
- 多 Agent。

## 2. 模块

| 模块 | 职责 |
|---|---|
| `ai-platform-bom` | 统一依赖版本 |
| `ai-ai-api` | 契约、DTO、SPI |
| `ai-ai-core` | 模型、对话、知识库、工具运行时 |
| `ai-ai-web` | HTTP 与 SSE |
| `ai-ai-spring-boot-starter` | 自动装配 |
| `ai-ai-test` | 测试支持 |

## 3. SPI

```java
public interface AiCurrentUserProvider {
    String currentUsername();
}

public interface AiTool {
    String code();
    String name();
    String description();
    String inputSchema();
    String execute(Map<String, Object> arguments) throws Exception;
}
```

## 4. 配置

```yaml
ai:
  platform:
    provider-code: default
    provider-name: Default Provider
    api-type: openai
    base-url: https://api.openai.com
    api-key:
    model: gpt-4o-mini
    max-output-tokens: 2048
    knowledge-top-k: 5
```

## 5. 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/chat/stream` | SSE 对话 |
| GET | `/api/chat/sessions` | 会话列表 |
| GET | `/api/chat/sessions/{id}/messages` | 会话消息 |
| DELETE | `/api/chat/sessions/{id}` | 删除会话 |
| POST | `/api/knowledge/upload` | 上传文档 |
| GET | `/api/knowledge/documents` | 文档列表 |
| DELETE | `/api/knowledge/documents/{id}` | 删除文档 |
| GET | `/api/knowledge/documents/{id}/chunks` | 查看切片 |
| POST | `/api/knowledge/search` | 检索测试 |
| GET | `/api/experts` | 专家列表 |
| GET | `/api/experts/{id}` | 专家详情 |
| POST | `/api/experts/{id}` | 更新专家 |
| GET | `/api/settings/provider` | 供应商配置 |
| POST | `/api/settings/provider` | 保存供应商 |
| POST | `/api/settings/provider/test` | 测试连接 |
| GET | `/api/health` | 健康检查 |

认证由业务仓拦截器负责；框架通过 `AiCurrentUserProvider` 获取当前用户。

## 6. 数据表

框架表：

```text
ai_provider
ai_model
ai_expert
ai_expert_tool
ai_tool
ai_knowledge_base
ai_knowledge_document
ai_knowledge_chunk
ai_chat_session
ai_chat_message
ai_chat_citation
```

初始化脚本：`classpath:db/ai-platform.sql`。

业务表由业务仓维护。

## 7. 自动装配

- 入口：`AiPlatformAutoConfiguration`；
- 扫描：`com.platform.ai.core`、`com.platform.ai.web`；
- 配置：`AiPlatformProperties`；
- 当前用户：业务仓提供 Bean；缺失时默认 `anonymous`。

## 8. 验收

1. `mvn install` 框架通过；
2. `ai-learn` 依赖 Starter 后编译、测试、打包通过；
3. 启动后 `/api/health` 返回 200；
4. 登录、专家、知识库接口可用；
5. 工具启动同步成功；
6. 对话、知识库、工具代码只保留在框架仓。

## 9. 与 PRD/原型的边界

本版本是框架工程重构，不新增产品交互，因此不新增 PRD 和原型。

- 输入：`ai-learn` 现有行为、任务规格、框架契约；
- 输出：可复用 Starter 与 `ai-learn` 消费验证；
- 后续新增业务功能时，仍按 `原型 → PRD → specs → 开发` 流程执行。
