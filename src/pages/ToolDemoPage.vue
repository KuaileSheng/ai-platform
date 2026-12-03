<script setup lang="ts">
import { Button, Tag } from 'ant-design-vue';
import { ref } from 'vue';

import type { MockTool } from '../mock/tools';

import { mockTools, runMockTool } from '../mock/tools';

const tools = ref<MockTool[]>(mockTools);
const running = ref('');
const result = ref('');

async function run(tool: MockTool): Promise<void> {
  running.value = tool.name;
  result.value = '';
  try {
    result.value = await runMockTool(tool.name);
  } finally {
    running.value = '';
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
      原型页面：只读工具直接执行；写入/危险工具需人工确认。
    </p>

    <div v-for="tool in tools" :key="tool.name" class="tool-result">
      <strong>{{ tool.title }}</strong>
      <Tag :color="levelColor(tool.level)">{{ tool.level }}</Tag>
      <div class="chat-meta">{{ tool.description }}</div>
      <Button
        :loading="running === tool.name"
        :disabled="running !== ''"
        type="primary"
        @click="run(tool)"
      >
        执行
      </Button>
    </div>

    <pre v-if="result" class="tool-result">{{ result }}</pre>
    <div class="spec-hint">对应规格：specs/pages.md、specs/mock-api.md</div>
  </section>
</template>
