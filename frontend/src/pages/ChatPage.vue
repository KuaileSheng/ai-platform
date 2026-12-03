<script setup lang="ts">
import { Button, Input, Select, Tag } from 'ant-design-vue';
import { computed, nextTick, onMounted, ref } from 'vue';

import { api, streamChat } from '../api/client';

interface Citation {
  id: string;
  documentTitle: string;
  sectionPath?: string;
  content?: string;
}

interface ToolEvent {
  callId: number;
  toolCode: string;
  toolName: string;
  level: string;
  status: string;
  message?: string;
  confirmationId?: string;
}

interface Message {
  role: 'user' | 'assistant';
  content: string;
  citations?: Citation[];
  tools?: ToolEvent[];
}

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

const sessions = ref<Session[]>([]);
const experts = ref<Expert[]>([]);
const bases = ref<Base[]>([]);
const sessionId = ref<number | null>(null);
const expertId = ref<number | null>(null);
const knowledgeBaseId = ref<number | null>(null);
const messages = ref<Message[]>([]);
const input = ref('');
const sending = ref(false);
const expandedCitation = ref('');
const listRef = ref<HTMLElement>();

const canSend = computed(() => input.value.trim().length > 0 && !sending.value);

async function scrollToBottom(): Promise<void> {
  await nextTick();
  listRef.value?.scrollTo({ top: listRef.value.scrollHeight });
}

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
  await scrollToBottom();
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
  await scrollToBottom();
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
          void scrollToBottom();
        } else if (event.name === 'replace') {
          assistant.content = String(data.content || '');
        } else if (event.name === 'citations') {
          assistant.citations = (data.citations as Citation[]) || [];
        } else if (event.name === 'tool') {
          const tool = data as unknown as ToolEvent;
          assistant.tools = [...(assistant.tools || [])];
          const index = assistant.tools.findIndex((item) => item.callId === tool.callId);
          if (index >= 0) {
            assistant.tools[index] = tool;
          } else {
            assistant.tools.push(tool);
          }
          void scrollToBottom();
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
    await scrollToBottom();
  }
}

async function confirmTool(tool: ToolEvent, approved: boolean): Promise<void> {
  if (!tool.confirmationId) {
    return;
  }
  try {
    const result = await api<{ executed: boolean; result?: string }>(
      `/api/chat/tools/${tool.confirmationId}/confirm`,
      { method: 'POST', body: { approved } },
    );
    tool.message = approved
      ? `已执行：${result.result || ''}`
      : '已取消';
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
      <h2 class="page-title">对话</h2>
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

      <div ref="listRef" class="messages">
        <div v-if="messages.length === 0" class="empty">
          可以问“现在几点”“查询杭州一厂的订单”或“新增订单怎么操作”。
        </div>
        <div
          v-for="(message, index) in messages"
          :key="index"
          class="message"
          :class="message.role"
        >
          <div>{{ message.content || '思考中…' }}</div>

          <div v-if="message.tools?.length" class="message-meta">
            <div v-for="tool in message.tools" :key="tool.callId" class="tool-line">
              工具 {{ tool.toolName }}：{{ tool.status }}
              <Tag :color="tool.level === 'READ' ? 'green' : 'orange'">
                {{ tool.level }}
              </Tag>
              <span v-if="tool.message"> · {{ tool.message }}</span>
              <template v-if="tool.status === 'pending_confirmation' && tool.confirmationId">
                <Button size="small" type="primary" @click="confirmTool(tool, true)">
                  确认执行
                </Button>
                <Button size="small" @click="confirmTool(tool, false)">取消</Button>
              </template>
            </div>
          </div>

          <div v-if="message.citations?.length" class="message-meta">
            引用：
            <span
              v-for="citation in message.citations"
              :key="citation.id"
              class="citation"
              @click="toggleCitation(citation.id)"
            >
              [{{ citation.id }}] {{ citation.documentTitle }}
            </span>
            <pre
              v-for="citation in message.citations.filter(
                (item) => item.id === expandedCitation,
              )"
              :key="citation.id"
              class="citation-content"
            >{{ citation.content }}</pre>
          </div>
        </div>
      </div>

      <div class="toolbar" style="margin-top: 12px; margin-bottom: 0;">
        <Input
          v-model:value="input"
          :disabled="sending"
          placeholder="输入问题，Enter 发送"
          @press-enter="send"
        />
        <Button :disabled="!canSend" :loading="sending" type="primary" @click="send">
          发送
        </Button>
      </div>
    </section>
  </div>
</template>
