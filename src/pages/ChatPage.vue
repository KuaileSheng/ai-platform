<script setup lang="ts">
import { Button, Input, Tag } from 'ant-design-vue';
import { nextTick, ref } from 'vue';

import type { MockCitation, MockToolCall } from '../mock/chat';

import { streamMockReply } from '../mock/chat';

interface ChatMessage {
  role: 'assistant' | 'user';
  content: string;
  citations?: MockCitation[];
  toolCall?: MockToolCall;
}

const messages = ref<ChatMessage[]>([
  {
    role: 'assistant',
    content: '你好，试试问“现在几点”“查询杭州一厂的订单”或“新增订单怎么操作”。',
  },
]);
const input = ref('');
const sending = ref(false);
const listRef = ref<HTMLElement>();

async function scrollToBottom(): Promise<void> {
  await nextTick();
  listRef.value?.scrollTo({ top: listRef.value.scrollHeight });
}

async function send(): Promise<void> {
  const question = input.value.trim();
  if (question === '' || sending.value) {
    return;
  }
  input.value = '';
  messages.value.push({ role: 'user', content: question });
  messages.value.push({ role: 'assistant', content: '' });
  const assistant = messages.value[messages.value.length - 1]!;
  sending.value = true;
  await scrollToBottom();
  try {
    const reply = await streamMockReply(question, (chunk) => {
      assistant.content += chunk;
      void scrollToBottom();
    });
    assistant.citations = reply.citations;
    assistant.toolCall = reply.toolCall;
  } finally {
    sending.value = false;
    await scrollToBottom();
  }
}
</script>

<template>
  <section class="page-card">
    <h2 class="page-title">对话</h2>
    <p class="page-desc">
      原型页面：流式输出、知识引用、工具调用均为本地 mock。
    </p>

    <div ref="listRef" class="chat-list">
      <div
        v-for="(message, index) in messages"
        :key="index"
        class="chat-message"
        :class="message.role"
      >
        <div>{{ message.content || '思考中…' }}</div>
        <div v-if="message.toolCall" class="chat-meta">
          工具：{{ message.toolCall.name }}
          <Tag color="blue">只读</Tag>
        </div>
        <div v-if="message.citations?.length" class="chat-meta">
          引用：
          <Tag v-for="citation in message.citations" :key="citation.id">
            [{{ citation.id }}] {{ citation.title }}
          </Tag>
        </div>
      </div>
    </div>

    <div class="chat-composer">
      <Input
        v-model:value="input"
        :disabled="sending"
        placeholder="输入问题，Enter 发送"
        @press-enter="send"
      />
      <Button :loading="sending" type="primary" @click="send">发送</Button>
    </div>
    <div class="spec-hint">对应规格：specs/states.md、specs/mock-api.md</div>
  </section>
</template>
