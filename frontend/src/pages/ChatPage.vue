<script setup lang="ts">
import { ChatComposer, ChatMessageList } from '@ai-platform/chat';
import type {
  AiChatMessage,
  AiCitation,
  AiToolEvent,
  AiWebCitation,
} from '@ai-platform/chat';
import { Button, Select, Tag } from 'ant-design-vue';
import { computed, onMounted, ref } from 'vue';

import { api, streamChat } from '../api/client';
import { useSessionStore } from '../stores/session';

interface Session {
  id: number;
  title: string;
}

interface Expert {
  id: number;
  name: string;
}

interface Base {
  id: number;
  name: string;
  default_flag: boolean;
}

const sessionStore = useSessionStore();
const sessions = ref<Session[]>([]);
const experts = ref<Expert[]>([]);
const bases = ref<Base[]>([]);
const sessionId = ref<number | null>(null);
const expertId = ref<number | null>(null);
const knowledgeBaseId = ref<number | null>(null);
const messages = ref<AiChatMessage[]>([]);
const input = ref('');
const sending = ref(false);
const expandedCitation = ref('');

const scopeLabel = computed(() => (sessionStore.isAdmin ? '开放助手' : '企业助手'));
const scopeColor = computed(() => (sessionStore.isAdmin ? 'blue' : 'green'));
const emptyText = computed(() =>
  sessionStore.isAdmin
    ? '开放模式：可以问任何问题；涉及企业系统时会优先检索知识库。'
    : '企业模式：可以问“现在几点”“查询杭州一厂的订单”或“新增订单怎么操作”。',
);

async function loadSessions(): Promise<void> {
  sessions.value = await api<Session[]>('/api/chat/sessions');
}

async function loadOptions(): Promise<void> {
  const [expertList, baseList] = await Promise.all([
    api<Expert[]>('/api/experts'),
    api<Base[]>('/api/knowledge/bases'),
  ]);
  experts.value = expertList;
  bases.value = baseList;
  const defaultExpert = expertList[0];
  if (!expertId.value && defaultExpert) {
    expertId.value = defaultExpert.id;
  }
  const defaultBase = baseList.find((item) => item.default_flag) || baseList[0];
  if (!knowledgeBaseId.value && defaultBase) {
    knowledgeBaseId.value = defaultBase.id;
  }
}

async function openSession(id: number): Promise<void> {
  sessionId.value = id;
  const history = await api<Array<{ role: string; content: string }>>(
    `/api/chat/sessions/${id}/messages`,
  );
  messages.value = history.map((item) => ({
    role: item.role === 'USER' ? 'user' : 'assistant',
    content: item.content || '',
  }));
}

function newSession(): void {
  sessionId.value = null;
  messages.value = [];
}

async function send(): Promise<void> {
  const content = input.value.trim();
  if (!content || sending.value) {
    return;
  }
  input.value = '';
  messages.value.push({ role: 'user', content });
  messages.value.push({ role: 'assistant', content: '' });
  const assistant = messages.value[messages.value.length - 1]!;
  sending.value = true;
  try {
    await streamChat(
      {
        sessionId: sessionId.value,
        expertId: expertId.value,
        knowledgeBaseId: knowledgeBaseId.value,
        content,
      },
      (event) => {
        const data = event.data;
        if (event.name === 'session') {
          sessionId.value = Number(data.sessionId);
          void loadSessions();
        } else if (event.name === 'delta') {
          assistant.content += String(data.content || '');
        } else if (event.name === 'replace') {
          assistant.content = String(data.content || '');
        } else if (event.name === 'citations') {
          assistant.citations = (data.citations as AiCitation[]) || [];
        } else if (event.name === 'web_citations') {
          assistant.webCitations = (data.citations as AiWebCitation[]) || [];
        } else if (event.name === 'tool') {
          const tool = data as unknown as AiToolEvent;
          assistant.tools = [...(assistant.tools || [])];
          const index = assistant.tools.findIndex((item) => item.callId === tool.callId);
          if (index >= 0) {
            assistant.tools[index] = tool;
          } else {
            assistant.tools.push(tool);
          }
        } else if (event.name === 'error') {
          assistant.content += `\n生成失败：${data.message || '未知错误'}`;
        } else if (event.name === 'done') {
          void loadSessions();
        }
      },
    );
  } catch (exception) {
    assistant.content += `\n生成失败：${(exception as Error).message}`;
  } finally {
    sending.value = false;
  }
}

async function confirmTool(tool: AiToolEvent, approved: boolean): Promise<void> {
  if (!tool.confirmationId) {
    return;
  }
  try {
    const result = await api<{ executed: boolean; result?: string }>(
      `/api/chat/tools/${tool.confirmationId}/confirm`,
      { method: 'POST', body: { approved } },
    );
    tool.message = approved ? `已执行：${result.result || ''}` : '已取消';
  } catch (exception) {
    tool.message = (exception as Error).message;
  }
}

function toggleCitation(id: string): void {
  expandedCitation.value = expandedCitation.value === id ? '' : id;
}

onMounted(async () => {
  await Promise.all([loadSessions(), loadOptions()]);
});
</script>

<template>
  <div class="chat-layout">
    <aside class="page-card">
      <div class="toolbar">
        <Button block type="primary" @click="newSession">+ 新对话</Button>
      </div>
      <div v-if="sessions.length === 0" class="empty">暂无会话</div>
      <div v-else class="session-list">
        <button
          v-for="item in sessions"
          :key="item.id"
          class="session-item"
          :class="{ active: item.id === sessionId }"
          @click="openSession(item.id)"
        >
          {{ item.title }}
        </button>
      </div>
    </aside>

    <section class="page-card">
      <h2 class="page-title">
        对话
        <Tag :color="scopeColor">{{ scopeLabel }}</Tag>
      </h2>
      <div class="toolbar">
        <label>
          专家
          <Select
            :model-value="expertId ?? undefined"
            :options="experts.map((item) => ({ label: item.name, value: item.id }))"
            style="width: 160px;"
            @update:model-value="(value: unknown) => (expertId = Number(value))"
          />
        </label>
        <label>
          知识库
          <Select
            :model-value="knowledgeBaseId ?? undefined"
            :options="bases.map((item) => ({ label: item.name, value: item.id }))"
            style="width: 180px;"
            @update:model-value="(value: unknown) => (knowledgeBaseId = Number(value))"
          />
        </label>
      </div>

      <ChatMessageList
        :messages="messages"
        :expanded-citation="expandedCitation"
        :empty-text="emptyText"
        @citation-click="toggleCitation"
        @tool-confirm="confirmTool"
      />

      <ChatComposer
        v-model="input"
        :disabled="sending"
        :loading="sending"
        :placeholder="sessionStore.isAdmin ? '输入任何问题，Enter 发送' : '输入企业系统相关问题，Enter 发送'"
        @send="send"
      />
    </section>
  </div>
</template>
