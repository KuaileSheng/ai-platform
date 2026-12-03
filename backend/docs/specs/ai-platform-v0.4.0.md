# ai-platform v0.4.0 规格说明

## 1. 范围

在 v0.3.0 基础上增加角色权限：

- 普通用户与配置管理员；
- 管理接口守卫；
- 工具风险级别与角色过滤。

## 2. 角色

| 角色 | 权限 |
|---|---|
| 普通用户 | 对话、查看知识库、只读工具 |
| 配置管理员 | 知识库维护、专家/供应商配置、写入/危险工具 |

## 3. SPI

```java
public interface AiCurrentUserProvider {
    String currentUsername();
    default boolean isAdministrator() {
        return false;
    }
}
```

## 4. 管理接口

以下接口要求配置管理员，否则返回 `403`：

- `POST /api/knowledge/upload`
- `DELETE /api/knowledge/documents/{id}`
- `GET/POST /api/experts/**`
- `GET/POST /api/settings/provider/**`

普通用户仍可访问：

- `GET /api/knowledge/documents`
- `GET /api/knowledge/documents/{id}/chunks`
- `POST /api/knowledge/search`
- `/api/chat/**`

## 5. 工具级别

```java
public enum AiToolLevel {
    READ,
    WRITE,
    DANGER
}
```

- `AiTool.level()` 默认 `READ`；
- `ai_tool.level` 落库；
- 专家画像按角色过滤：普通用户只暴露 `READ`；
- 配置管理员可用全部工具，写入/危险工具仍需人工确认。

## 6. 验收

1. 普通用户访问管理接口返回 403；
2. 管理员访问管理接口返回 200；
3. 普通用户知识库列表与检索可用；
4. 普通用户只暴露只读工具；
5. 管理员可使用全部工具。
