# Breaking Changes

记录会影响业务仓升级的破坏性变更。普通新增与修复写入 `CHANGELOG.md`，这里只记录必须人工处理的变更。

## 记录格式

```text
## vX.Y.Z - YYYY-MM-DD

### 影响范围
- 框架模块 / 业务仓 / 配置项 / 数据库

### 变更
- 删除或重命名的接口、类、配置
- 不兼容的默认行为变化
- 必须执行的迁移或数据修复

### 升级步骤
1. ...
2. ...
```

## 变更记录

### v0.5.0 - 2026-12-03

#### 变更

- `ChatRequest` 增加 `knowledgeBaseId`。
- 知识库新增多库接口，旧接口保留。
- 写入/危险工具不再直接执行，改为 `confirmationId` 确认。
- 工具确认新增 `/api/chat/tools/{id}/confirm`。

#### 升级步骤

1. 前端传输 `knowledgeBaseId`；
2. 处理 `pending_confirmation` 工具事件；
3. 调用确认接口；
4. 知识库页面切换到多库接口。

### v0.4.0 - 2026-12-03

#### 影响范围

- 框架 API、工具注册、数据库
- ai-learn 业务仓

#### 变更

- `AiCurrentUserProvider` 增加 `isAdministrator()` 默认方法。
- `AiTool` 增加 `level()` 默认方法。
- `ToolDef` 增加 `level` 字段，构造签名变化。
- `ai_tool` 增加 `level` 列。
- 管理接口要求配置管理员，否则 403。

#### 升级步骤

1. 业务仓按需覆盖 `isAdministrator()`；
2. 业务工具按需覆盖 `level()`；
3. 执行 `ai-platform.sql` 增加 `ai_tool.level`；
4. 前端按 403 处理无权限。

### v0.3.0 - 2026-12-03

#### 影响范围

- ai-learn 业务仓
- 框架配置与数据库初始化

#### 变更

- 通用 AI 代码从 `com.learn.ai` 迁移到 `com.platform.ai`。
- 模型配置从 `app.ai.*` 迁移到 `ai.platform.*`。
- 框架表初始化迁移到 `classpath:db/ai-platform.sql`。
- 业务仓需实现 `AiCurrentUserProvider`，并依赖 `ai-ai-spring-boot-starter`。

#### 升级步骤

1. 引入 `ai-platform-bom`；
2. 添加 `ai-ai-spring-boot-starter`；
3. 调整模型配置到 `ai.platform.*`；
4. 实现 `AiCurrentUserProvider`；
5. schema 初始化增加 `classpath:db/ai-platform.sql`。

### v0.1.0 - 2026-12-03

- 初始化框架仓，暂无破坏性变更。
