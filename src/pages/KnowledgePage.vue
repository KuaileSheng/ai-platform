<script setup lang="ts">
import { Button, Input, Tag } from 'ant-design-vue';
import { storeToRefs } from 'pinia';
import { computed, ref } from 'vue';

import type {
  MockKnowledgeBase,
  MockKnowledgeDocument,
} from '../mock/knowledge';
import { useSessionStore } from '../stores/session';

import {
  createMockDocument,
  createMockKnowledgeBase,
  mockDocuments,
  mockKnowledgeBases,
} from '../mock/knowledge';

const session = useSessionStore();
const { isAdmin } = storeToRefs(session);
const bases = ref<MockKnowledgeBase[]>([...mockKnowledgeBases]);
const documents = ref<MockKnowledgeDocument[]>([...mockDocuments]);
const selectedBaseId = ref(
  bases.value.find((item) => item.defaultFlag)?.id ?? bases.value[0]?.id ?? '',
);
const keyword = ref('');
const newBaseName = ref('');
const uploading = ref(false);

const selectedBase = computed(() =>
  bases.value.find((item) => item.id === selectedBaseId.value),
);

const baseDocuments = computed(() =>
  documents.value.filter((item) => item.baseId === selectedBaseId.value),
);

const filteredDocuments = computed(() => {
  const text = keyword.value.trim();
  if (text === '') {
    return baseDocuments.value;
  }
  return baseDocuments.value.filter(
    (item) => item.title.includes(text) || item.fileName.includes(text),
  );
});

function baseCount(baseId: string): number {
  return documents.value.filter((item) => item.baseId === baseId).length;
}

function addBase(): void {
  if (!isAdmin.value) {
    return;
  }
  const name = newBaseName.value.trim();
  if (name === '') {
    return;
  }
  if (bases.value.some((item) => item.name === name)) {
    return;
  }
  const base = createMockKnowledgeBase(name);
  bases.value.push(base);
  selectedBaseId.value = base.id;
  newBaseName.value = '';
}

async function upload(): Promise<void> {
  if (!isAdmin.value || selectedBaseId.value === '') {
    return;
  }
  uploading.value = true;
  await new Promise((resolve) => {
    setTimeout(resolve, 500);
  });
  documents.value.unshift(createMockDocument(selectedBaseId.value, 'new-guide.md'));
  uploading.value = false;
}

function remove(id: string): void {
  if (!isAdmin.value) {
    return;
  }
  documents.value = documents.value.filter((item) => item.id !== id);
}

function statusColor(status: MockKnowledgeDocument['status']): string {
  if (status === 'READY') {
    return 'green';
  }
  if (status === 'PARSING') {
    return 'blue';
  }
  return 'red';
}
</script>

<template>
  <section class="page-card">
    <h2 class="page-title">知识库</h2>
    <p class="page-desc">
      原型页面：多知识库分组、上传、解析状态、删除均为本地模拟。
      <Tag v-if="!isAdmin" color="blue">普通用户只读</Tag>
      <Tag v-else color="green">配置管理员可维护</Tag>
    </p>

    <div class="base-tabs">
      <Button
        v-for="base in bases"
        :key="base.id"
        :type="base.id === selectedBaseId ? 'primary' : 'default'"
        @click="selectedBaseId = base.id"
      >
        {{ base.name }}
        <Tag v-if="base.defaultFlag" color="blue">默认</Tag>
        <span class="base-count">{{ baseCount(base.id) }}</span>
      </Button>
    </div>

    <div v-if="isAdmin" class="chat-composer">
      <Input
        v-model:value="newBaseName"
        placeholder="新建知识库名称"
        @press-enter="addBase"
      />
      <Button @click="addBase">新建知识库</Button>
    </div>

    <div class="chat-composer">
      <Input v-model:value="keyword" allow-clear placeholder="搜索当前知识库文档" />
      <Button
        v-if="isAdmin"
        :loading="uploading"
        type="primary"
        @click="upload"
      >
        模拟上传到「{{ selectedBase?.name ?? '-' }}」
      </Button>
    </div>

    <div v-if="filteredDocuments.length === 0" class="tool-result">
      当前知识库暂无文档，点击“模拟上传”。
    </div>
    <div v-for="item in filteredDocuments" :key="item.id" class="tool-result">
      <strong>{{ item.title }}</strong>
      <Tag :color="statusColor(item.status)">{{ item.status }}</Tag>
      <div class="chat-meta">
        {{ item.fileName }} · {{ item.chunkCount }} 个切片 · {{ item.updatedAt }}
      </div>
      <Button v-if="isAdmin" danger size="small" @click="remove(item.id)">
        删除
      </Button>
    </div>
    <div class="spec-hint">对应规格：specs/fields.md、specs/states.md</div>
  </section>
</template>
