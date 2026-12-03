# 后端开发规范（Java / Spring）

适用于框架仓 Java 模块与 Starter。

## 1. 技术基线

| 项 | 约定 |
|---|---|
| JDK | 25 |
| Spring Boot | 4.1.x |
| Spring AI | 2.0.x |
| 构建 | Maven 多模块 |
| 包名 | `com.platform.ai.*` |
| 测试 | JUnit 5、Mockito、Testcontainers、WireMock |

技术版本变化必须先更新 `BREAKING-CHANGES.md` 或 `CHANGELOG.md`。

## 2. 模块结构

```text
ai-platform-ai/
├─ ai-ai-api/                  # 契约、DTO、SPI、错误码
├─ ai-ai-core/                 # 模型、对话、知识库、工具运行时
├─ ai-ai-web/                  # HTTP / SSE 接口
├─ ai-ai-spring-boot-starter/  # 自动装配、默认配置
└─ ai-ai-test/                 # Mock、契约测试基类
```

依赖方向：

```text
web -> core -> api
starter -> core + web
test -> api + core
```

禁止：

- `api` 依赖 `core`；
- `core` 依赖 `web`；
- 框架依赖任何业务仓；
- 业务模块直接访问其他模块 Mapper。

## 3. Starter 规范

- 使用 `@ConfigurationProperties` 暴露配置；
- 使用 `@ConditionalOnMissingBean` 允许业务覆盖；
- 所有默认 Bean 必须有条件开关；
- 自动装配类写入 `META-INF/spring/...AutoConfiguration.imports`；
- Starter 不包含业务默认值，不给业务表建数据；
- 新增配置项必须写入 `README.md` 或 `docs/`。

## 4. 分层职责

| 层 | 只做 | 禁止 |
|---|---|---|
| `api` | 契约、DTO、SPI、枚举 | Spring Web、数据库、业务实现 |
| `core` | 运行时、编排、领域规则 | 直接返回 Web 响应 |
| `web` | Controller、参数校验、SSE | 业务规则、直接操作 Mapper |
| `starter` | 自动装配、属性绑定 | 业务逻辑 |

## 5. 数据库

- 框架只维护自己的表：`ai_provider`、`ai_model`、`ai_expert`、`ai_tool`、`ai_knowledge_*`、`ai_chat_*` 等。
- 业务表由业务仓维护，框架不得创建。
- 迁移脚本必须幂等，已执行脚本不可修改。
- 新增表默认包含：主键、创建/更新时间、必要的逻辑删除和租户字段。
- 索引、唯一约束和迁移版本纳入契约测试。

## 6. 异常与返回

- 框架使用统一异常类型和错误码；
- 不把底层异常直接抛给调用方；
- 错误码集中定义，禁止散落字符串；
- SSE 错误必须可识别、可结束流。

## 7. 测试与验证

必须覆盖：

- 核心运行时单元测试；
- Starter 自动装配测试；
- 模型调用 Mock，不依赖真实外部服务；
- 数据库相关测试优先 Testcontainers；
- 契约测试：SPI、配置项、错误码、迁移。

常用命令（模块建立后生效）：

```bash
mvn -q -DskipTests compile
mvn -q test
```

## 8. 禁止事项

- 在框架中写具体业务规则；
- 在框架中引用业务仓类；
- 把 Prompt 文本硬编码在 Java 类中；
- 在日志中输出 API Key、Token、完整用户数据；
- 绕过测试直接发布。
