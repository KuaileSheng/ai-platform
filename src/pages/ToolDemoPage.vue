<script setup lang="ts">
import { Button, Modal, Tag } from 'ant-design-vue';
import { storeToRefs } from 'pinia';
import { ref } from 'vue';

import type { MockTool } from '../mock/tools';
import { useSessionStore } from '../stores/session';

import { mockTools, runMockTool } from '../mock/tools';

const session = useSessionStore();
const { isAdmin } = storeToRefs(session);

const tools = ref<MockTool[]>(mockTools);
const running = ref('');
const result = ref('');
const pendingTool = ref<MockTool>();
const confirmOpen = ref(false);

async function run(tool: MockTool): Promise<void> {
  running.value = tool.name;
  result.value = '';
  try {
    result.value = await runMockTool(tool.name);
  } finally {
    running.value = '';
  }
}

function requestRun(tool: MockTool): void {
  if (!isAdmin.value && tool.level !== 'READ') {
    return;
  }
  if (tool.requiresConfirmation) {
    pendingTool.value = tool;
    confirmOpen.value = true;
    return;
  }
  void run(tool);
}

async function confirmRun(): Promise<void> {
  const tool = pendingTool.value;
  pendingTool.value = undefined;
  confirmOpen.value = false;
  if (tool) {
    await run(tool);
  }
}

function levelColor(level: MockTool['level']): string {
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
    <h2 class="page-title">工具演示</h2>
    <p class="page-desc">
      原型页面：只读工具直接执行；写入/危险工具仅配置管理员可用，并且必须人工确认。
      <Tag v-if="!isAdmin" color="blue">普通用户仅只读</Tag>
    </p>

    <div v-for="tool in tools" :key="tool.name" class="tool-result">
      <strong>{{ tool.title }}</strong>
      <Tag :color="levelColor(tool.level)">{{ tool.level }}</Tag>
      <Tag v-if="tool.requiresConfirmation" color="orange">需要确认</Tag>
      <Tag v-if="!isAdmin && tool.level !== 'READ'" color="red">仅管理员</Tag>
      <div class="chat-meta">{{ tool.description }}</div>
      <Button
        :loading="running === tool.name"
        :disabled="running !== '' || (!isAdmin && tool.level !== 'READ')"
        :type="tool.level === 'DANGER' ? 'default' : 'primary'"
        @click="requestRun(tool)"
      >
        执行
      </Button>
    </div>

    <pre v-if="result" class="tool-result">{{ result }}</pre>
    <div class="spec-hint">对应规格：specs/pages.md、specs/mock-api.md</div>

    <Modal
      v-model:open="confirmOpen"
      cancel-text="取消"
      ok-text="确认执行"
      title="确认执行工具"
      @ok="confirmRun"
    >
      <p>
        工具：{{ pendingTool?.title }}（{{ pendingTool?.level }}）
      </p>
      <p>{{ pendingTool?.description }}</p>
      <p class="chat-meta">确认后才调用工具，取消不产生任何数据变更。</p>
    </Modal>
  </section>
</template>
