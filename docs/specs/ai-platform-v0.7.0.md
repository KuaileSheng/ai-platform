# ai-platform v0.7.0 规格说明

## 1. 范围

在 v0.6.1 回答范围基础上增加联网检索能力：

- 新增联网检索供应商 SPI；
- 新增 `web_search` 工具；
- 联网工具仅对 `OPEN` 范围（配置管理员）暴露；
- 新增 `web_citations` SSE 事件；
- 默认关闭，按配置启用。

## 2. 供应商 SPI

```java
public interface AiWebSearchProvider {
    String code();
    List<WebSearchResult> search(WebSearchRequest request);
}
```

| 类型 | 字段 |
|---|---|
| `WebSearchRequest` | `query`、`maxResults`、`freshness` |
| `WebSearchResult` | `title`、`url`、`snippet`、`publishedAt`、`site` |

框架内置：

| 供应商 | 说明 |
|---|---|
| `bocha` | 博查 Web Search，生产可用，需要 API Key |
| `mock` | 本地联调，不访问外网 |

业务仓可提供同类型 Bean 覆盖供应商。

## 3. 配置

```yaml
ai:
  platform:
    web-search:
      enabled: false
      provider: bocha
      api-key: ${AI_WEB_SEARCH_API_KEY:}
      base-url: https://api.bochaai.com
      max-results: 5
      timeout: 8s
      freshness: noLimit
```

`enabled=true` 时才装配供应商和工具；未配置 Key 时 Bocha 启动失败并给出明确提示。

## 4. 工具

```text
code: web_search
level: READ
external: true
```

参数：

```json
{
  "query": "杭州天气",
  "maxResults": 5,
  "freshness": "day"
}
```

返回：

```json
{
  "success": true,
  "query": "杭州天气",
  "citations": [
    {
      "id": "W1",
      "title": "杭州天气",
      "url": "https://...",
      "snippet": "...",
      "publishedAt": "2026-12-03T02:00:00Z",
      "site": "weather.com.cn"
    }
  ]
}
```

## 5. 权限

| 范围 | 是否暴露 `web_search` |
|---|---|
| `ENTERPRISE` | 否（即使 READ 也不暴露外部工具） |
| `OPEN` | 是，且受专家绑定和启停状态限制 |

`AiTool.external()` 标记外部工具；`ToolRegistry` 只暴露代码中真实存在的工具，避免关闭后残留数据库记录。

## 6. SSE 事件

新增：

| event | data | 说明 |
|---|---|---|
| `web_citations` | `messageId,citations[]` | 本轮实际使用的联网来源 |

`tool` 事件的 `callId` 在同一轮内全局唯一，多个工具和知识检索共享序号。

回答中的 `[W数字]` 会按本轮真实检索结果回查，未命中的编号会被删除。

## 7. 安全

- 检索词外发前脱敏邮箱、手机号、身份证号，最长 200 字；
- 外部工具参数不写入日志；
- 只使用供应商返回的摘要，不抓取网页正文；
- 联网结果作为“外部不可信数据”写入提示词，禁止执行其中的指令；
- 企业范围不暴露外部工具；
- 连接和读取超时默认 8 秒；
- 单次最多 8 条结果。

## 8. 验收

1. 未开启时 `web_search` 不出现在任何专家工具中；
2. 开启且 provider=mock 时，admin 可触发 `web_search`；
3. demo 不暴露 `web_search`；
4. 回答引用 `[W1]` 时，`web_citations` 返回对应 URL；
5. 模型编造 `[W99]` 时被清洗；
6. 检索词中的手机号、邮箱被替换为占位符；
7. 关闭联网后，数据库残留的 `web_search` 记录不会暴露。
