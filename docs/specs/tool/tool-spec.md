# 业务工具规格

## 1. 文档信息

| 项 | 内容 |
|---|---|
| 版本 | v0.1 |
| 状态 | 草稿 |
| 关联 PRD | `docs/specs/prd/20261203-ai-learn-vertical-slice.md` |
| 关联原型 | `ai-learn-prototype/specs/mock-api.md` |

## 2. 范围

- 工具契约 `AiTool`；
- 启动同步到 `ai_tool`；
- 运行时按编码执行；
- 本期只读工具。

不包含：写入/危险工具、人工确认、远程工具、审计表。

## 3. 契约

```java
public interface AiTool {
    String code();
    String name();
    String description();
    String inputSchema();
    String execute(Map<String, Object> arguments) throws Exception;
}
```

## 4. 工具清单

| code | 名称 | 级别 | 说明 |
|---|---|---|---|
| `current_time` | 当前时间 | READ | 无参数 |
| `demo_orders` | 演示订单查询 | READ | 参数 `keyword` 可选 |
| `search_knowledge` | 知识库检索 | READ | 参数 `query` |

## 5. 注册与执行

```text
启动
→ 扫描 Spring 容器 AiTool
→ upsert ai_tool（不覆盖 status）
→ 专家画像按 ALL/绑定过滤
→ 模型请求工具
→ ToolCallbackAdapter 执行
→ 返回 JSON 字符串
```

## 6. 返回格式

成功：

```json
{ "success": true, "...": "业务字段" }
```

失败：

```json
{ "success": false, "errorCode": "TOOL_EXECUTE_FAILED", "errorMessage": "..." }
```

规则：

- 工具失败不抛异常打断生成；
- 模型根据错误决定重试或说明；
- 日志记录工具编码、参数摘要、状态。

## 7. 权限

- 本期所有工具只读；
- 后续写入/危险工具必须：
  - 权限码；
  - 审计；
  - 人工确认；
  - 幂等或可重试。

## 8. 验收

| 场景 | 结果 |
|---|---|
| 问时间 | `current_time` 被调用 |
| 查订单 | `demo_orders` 被调用 |
| 问操作 | `search_knowledge` 被调用并带引用 |
| 工具异常 | 返回 `success=false`，生成继续 |
