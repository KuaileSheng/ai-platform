<script setup lang="ts">
import { Button, Input, Tag } from 'ant-design-vue';
import { computed, ref } from 'vue';

import type { MockKnowledgeDocument } from '../mock/knowledge';

import { createMockDocument, mockDocuments } from '../mock/knowledge';

const documents = ref<MockKnowledgeDocument[]>([...mockDocuments]);
const keyword = ref('');
const uploading = ref(false);

const filteredDocuments = computed(() => {
  const text = keyword.value.trim();
  if (text === '') {
    return documents.value;
  }
  return documents.value.filter(
    (item) => item.title.includes(text) || item.fileName.includes(text),
  );
});

async function upload(): Promise<void> {
  uploading.value = true;
  await new Promise((resolve) => {
    setTimeout(resolve, 500);
  });
  documents.value.unshift(createMockDocument('new-guide.md'));
  uploading.value = false;
}

function remove(id: string): void {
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
    <p class="page-desc">原型页面：上传、解析状态、删除均为本地模拟。</p>

    <div class="chat-composer">
      <Input v-model:value="keyword" allow-clear placeholder="搜索文档" />
      <Button :loading="uploading" type="primary" @click="upload">
        模拟上传
      </Button>
    </div>

    <div v-if="filteredDocuments.length === 0" class="tool-result">
      暂无文档，点击“模拟上传”。
    </div>
    <div v-for="item in filteredDocuments" :key="item.id" class="tool-result">
      <strong>{{ item.title }}</strong>
      <Tag :color="statusColor(item.status)">{{ item.status }}</Tag>
      <div class="chat-meta">
        {{ item.fileName }} · {{ item.chunkCount }} 个切片 · {{ item.updatedAt }}
      </div>
      <Button danger size="small" @click="remove(item.id)">删除</Button>
    </div>
    <div class="spec-hint">对应规格：specs/fields.md、specs/states.md</div>
  </section>
</template>
