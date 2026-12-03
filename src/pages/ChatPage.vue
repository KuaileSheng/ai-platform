<script setup lang="ts">
import { Button, Input, Select, Tag } from 'ant-design-vue';
import { storeToRefs } from 'pinia';
import { nextTick, ref } from 'vue';

import type { MockCitation, MockToolCall } from '../mock/chat';
import { useSessionStore } from '../stores/session';

import { streamMockReply } from '../mock/chat';
import { mockKnowledgeBases } from '../mock/knowledge';

const session = useSessionStore();
const { isAdmin } = storeToRefs(session);

interface ChatMessage {
  role: 'assistant' | 'user';
  content: string;
  citations?: MockCitation[];
  toolCall?: MockToolCall;
  confirmed?: boolean;
}

const scopeOptions = [
  { label: '全部知识库', value: 'all' },
  ...mockKnowledgeBases.map((base) => ({
    label: base.name,
    value: base.id,
  })),
];

const messages = ref<ChatMessage[]>([
  {
    role: 'assistant',
    content: '你好，试试问“现在几点”“查询杭州一厂的订单”或“新增订单怎么操作”。',
  },
]);
const input = ref('');
const knowledgeScope = ref('all');
const sending = ref(false);
const expandedCitation = ref<MockCitation>();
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
  if (!isAdmin.value && /(修改|删除)/u.test(question)) {
    messages.value.push({
      role: 'assistant',
      content: '该操作涉及写入/删除，仅配置管理员可用。',
    });
    await scrollToBottom();
    return;
  }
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

function confirmTool(message: ChatMessage): void {
  if (!message.toolCall) {
    return;
  }
  message.confirmed = true;
  message.content += `\n\n工具 ${message.toolCall.name} 已执行：${message.toolCall.output}`;
}

function levelColor(level: MockToolCall['level']): string {
  if (level === 'READ') {
    return 'green';
  }
  if (level === 'WRITE') {
    return 'orange';
  }
  return 'red';
}
</script>

<template>
  <section class="page-card">
    <h2 class="page-title">对话</h2>
    <p class="page-desc">
      原型页面：流式输出、知识引用、引用展开、工具确认均为本地 mock。
    </p>

    <div class="chat-composer">
      <Select v-model:value="knowledgeScope" :options="scopeOptions" />
      <span class="chat-meta">检索范围</span>
    </div>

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
          <Tag :color="levelColor(message.toolCall.level)">
            {{ message.toolCall.level }}
          </Tag>
          <template
            v-if="
              message.toolCall.requiresConfirmation && message.confirmed !== true
            "
          >
            <Tag color="orange">待确认</Tag>
            <Button size="small" type="primary" @click="confirmTool(message)">
              确认执行
            </Button>
          </template>
          <Tag v-else-if="message.confirmed === true" color="green">
            已确认执行
          </Tag>
        </div>

        <div v-if="message.citations?.length" class="chat-meta">
          引用：
          <Tag
            v-for="citation in message.citations"
            :key="citation.id"
            class="citation-tag"
            @click="expandedCitation = citation"
          >
            [{{ citation.id }}] {{ citation.title }}
          </Tag>
        </div>
      </div>
    </div>

    <div v-if="expandedCitation" class="tool-result">
      <strong>
        [{{ expandedCitation.id }}] {{ expandedCitation.title }}
        <Tag>{{ expandedCitation.sectionPath }}</Tag>
      </strong>
      <div>{{ expandedCitation.content }}</div>
      <Button size="small" @click="expandedCitation = undefined">收起</Button>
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
