# AI Platform Front

可复用的 AI 前端包，供业务前端按需组合。

## 包

| 包 | 职责 |
|---|---|
| `@ai-platform/request` | 统一请求、SSE、Token、401 处理 |
| `@ai-platform/chat` | 对话消息、知识引用、联网来源、工具确认、输入框 |

## 使用

业务前端通过 Vite 别名或包依赖指向 `packages/*/src`，并复用同一个 `vue` 实例：

```ts
import { createAiClient } from '@ai-platform/request';
import { ChatComposer, ChatMessageList } from '@ai-platform/chat';

export const { api, streamChat } = createAiClient({ tokenKey: 'ai-learn-token' });
```

```vue
<ChatMessageList
  :messages="messages"
  :expanded-citation="expandedCitation"
  @citation-click="toggleCitation"
  @tool-confirm="confirmTool"
/>
<ChatComposer v-model="input" :loading="sending" @send="send" />
```

## 边界

- 只放通用 UI 与请求能力；
- 不放具体业务页面、业务 API 路径和业务规则；
- 业务项目通过别名或包依赖使用；
- 业务类型、页面和状态留在业务仓；
- 组件只受控：数据与事件由业务传入，组件内不直接调业务接口。

## 版本

见 `VERSION` 与 `CHANGELOG.md`。
