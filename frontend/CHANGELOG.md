# Changelog

## [Unreleased]

### Added

- `createAiClient.stream(path, payload, onEvent)`：通用 SSE 请求方法，业务前端不再复制解析逻辑。
- `AiStreamEvent` 类型；`streamChat` 改为委托 `stream('/api/chat/stream', ...)`，行为保持兼容。

## [0.2.0] - 2026-12-03

### Added

- `AiChatMessage` 增加 `webCitations`，消息列表展示可点击的联网来源。
- 导出 `AiWebCitation` 类型，对齐后端 `web_citations` 事件。

## [0.1.0] - 2026-12-03

### Added

- 初始化框架前端仓。
- 提取 `@ai-platform/request`：请求、SSE、Token、401。
- 提取 `@ai-platform/chat`：消息列表、引用展开、工具确认、输入框。
