<script setup lang="ts">
import { Button, Tag } from 'ant-design-vue';
import { nextTick, ref, watch } from 'vue';

import type { AiChatMessage, AiCitation, AiToolEvent } from '../types';

const props = withDefaults(
  defineProps<{
    messages: AiChatMessage[];
    expandedCitation?: string;
    emptyText?: string;
  }>(),
  {
    expandedCitation: '',
    emptyText: '暂无消息',
  },
);

const emit = defineEmits<{
  citationClick: [id: string];
  toolConfirm: [tool: AiToolEvent, approved: boolean];
}>();

const listRef = ref<HTMLElement>();

watch(
  () => props.messages,
  async () => {
    await nextTick();
    listRef.value?.scrollTo({ top: listRef.value.scrollHeight });
  },
  { deep: true },
);

function citationContent(citation: AiCitation): string {
  return citation.content || '';
}

function isSafeUrl(url: string): boolean {
  return /^https?:\/\//i.test(url);
}
</script>

<template>
  <div ref="listRef" class="ai-chat-messages">
    <div v-if="messages.length === 0" class="ai-chat-empty">
      {{ emptyText }}
    </div>
    <div
      v-for="(message, index) in messages"
      :key="index"
      class="ai-chat-message"
      :class="message.role"
    >
      <div>{{ message.content || '思考中…' }}</div>

      <div v-if="message.tools?.length" class="ai-chat-meta">
        <div v-for="tool in message.tools" :key="tool.callId" class="ai-chat-tool">
          工具 {{ tool.toolName }}：{{ tool.status }}
          <Tag :color="tool.level === 'READ' ? 'green' : 'orange'">
            {{ tool.level }}
          </Tag>
          <span v-if="tool.message"> · {{ tool.message }}</span>
          <template
            v-if="tool.status === 'pending_confirmation' && tool.confirmationId"
          >
            <Button size="small" type="primary" @click="emit('toolConfirm', tool, true)">
              确认执行
            </Button>
            <Button size="small" @click="emit('toolConfirm', tool, false)">取消</Button>
          </template>
        </div>
      </div>

      <div v-if="message.citations?.length" class="ai-chat-meta">
        引用：
        <span
          v-for="citation in message.citations"
          :key="citation.id"
          class="ai-chat-citation"
          @click="emit('citationClick', citation.id)"
        >
          [{{ citation.id }}] {{ citation.documentTitle }}
        </span>
        <pre
          v-for="citation in message.citations.filter(
            (item) => item.id === expandedCitation,
          )"
          :key="citation.id"
          class="ai-chat-citation-content"
        >{{ citationContent(citation) }}</pre>
      </div>

      <div v-if="message.webCitations?.length" class="ai-chat-meta">
        联网来源：
        <template v-for="citation in message.webCitations" :key="citation.id">
          <a
            v-if="isSafeUrl(citation.url)"
            :href="citation.url"
            class="ai-chat-web-citation"
            target="_blank"
            rel="noopener noreferrer"
          >
            [{{ citation.id }}] {{ citation.title }}
            <span v-if="citation.site"> · {{ citation.site }}</span>
          </a>
          <span v-else class="ai-chat-web-citation">
            [{{ citation.id }}] {{ citation.title }}
          </span>
        </template>
      </div>
    </div>
  </div>
</template>

<style scoped>
.ai-chat-messages {
  min-height: 360px;
  max-height: 560px;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 8px;
  background: #fafbfc;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.ai-chat-empty {
  color: #9ca3af;
  font-size: 13px;
}

.ai-chat-message {
  max-width: 85%;
  padding: 9px 12px;
  border-radius: 8px;
  line-height: 1.6;
  white-space: pre-wrap;
}

.ai-chat-message.user {
  align-self: flex-end;
  background: #e6f4ff;
}

.ai-chat-message.assistant {
  align-self: flex-start;
  background: #fff;
  border: 1px solid #e5e7eb;
}

.ai-chat-meta {
  margin-top: 6px;
  font-size: 12px;
  color: #6b7280;
}

.ai-chat-tool {
  margin-top: 6px;
  padding: 6px 8px;
  background: #fff8df;
  border: 1px solid #f0e3b5;
  border-radius: 8px;
}

.ai-chat-citation {
  display: inline-block;
  margin: 4px 4px 0 0;
  padding: 2px 8px;
  border: 1px dashed #c9d3e6;
  border-radius: 999px;
  cursor: pointer;
}

.ai-chat-web-citation {
  display: inline-block;
  margin: 4px 4px 0 0;
  padding: 2px 8px;
  border: 1px solid #b7d7ff;
  border-radius: 999px;
  color: #0958d9;
  text-decoration: none;
}

.ai-chat-web-citation:hover {
  background: #e6f4ff;
}

.ai-chat-citation-content {
  margin: 6px 0 0;
  padding: 8px 10px;
  background: #f7f9fc;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  white-space: pre-wrap;
}
</style>
