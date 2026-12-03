<script setup lang="ts">
import { Button, Input, Tag } from 'ant-design-vue';
import { computed, onMounted, ref } from 'vue';

import { api } from '../api/client';
import { useSessionStore } from '../stores/session';

interface Base {
  id: number;
  name: string;
  default_flag: boolean;
  document_count: number;
}

interface Document {
  id: number;
  title: string;
  file_name: string;
  chunk_count: number;
  created_at: string;
}

interface Citation {
  id: string;
  documentTitle: string;
  sectionPath?: string;
  content?: string;
}

const session = useSessionStore();
const bases = ref<Base[]>([]);
const documents = ref<Document[]>([]);
const selectedBaseId = ref<number | null>(null);
const newBaseName = ref('');
const keyword = ref('');
const uploading = ref(false);
const searchQuery = ref('');
const searchResults = ref<Citation[]>([]);
const fileInput = ref<HTMLInputElement>();

const isAdmin = computed(() => session.isAdmin);
const selectedBase = computed(() =>
  bases.value.find((item) => item.id === selectedBaseId.value),
);
const filteredDocuments = computed(() => {
  const text = keyword.value.trim();
  if (!text) {
    return documents.value;
  }
  return documents.value.filter(
    (item) => item.title.includes(text) || item.file_name.includes(text),
  );
});

async function loadBases(): Promise<void> {
  bases.value = await api<Base[]>('/api/knowledge/bases');
  const defaultBase = bases.value.find((item) => item.default_flag) || bases.value[0];
  if (!selectedBaseId.value && defaultBase) {
    selectedBaseId.value = defaultBase.id;
  }
}

async function loadDocuments(): Promise<void> {
  if (!selectedBaseId.value) {
    documents.value = [];
    return;
  }
  documents.value = await api<Document[]>(
    `/api/knowledge/bases/${selectedBaseId.value}/documents`,
  );
}

async function selectBase(id: number): Promise<void> {
  selectedBaseId.value = id;
  await loadDocuments();
}

async function createBase(): Promise<void> {
  const name = newBaseName.value.trim();
  if (!name) {
    return;
  }
  await api('/api/knowledge/bases', { method: 'POST', body: { name } });
  newBaseName.value = '';
  await loadBases();
}

async function upload(): Promise<void> {
  const file = fileInput.value?.files?.[0];
  if (!file || !selectedBaseId.value) {
    return;
  }
  uploading.value = true;
  const form = new FormData();
  form.append('file', file);
  form.append('title', file.name.replace(/\.[^.]+$/u, ''));
  try {
    await api(`/api/knowledge/bases/${selectedBaseId.value}/upload`, {
      method: 'POST',
      body: form,
    });
    if (fileInput.value) {
      fileInput.value.value = '';
    }
    await loadBases();
    await loadDocuments();
  } finally {
    uploading.value = false;
  }
}

async function remove(id: number): Promise<void> {
  if (!window.confirm('删除文档及其全部片段？')) {
    return;
  }
  await api(`/api/knowledge/documents/${id}`, { method: 'DELETE' });
  await loadBases();
  await loadDocuments();
}

async function search(): Promise<void> {
  const query = searchQuery.value.trim();
  if (!query) {
    return;
  }
  searchResults.value = await api<Citation[]>('/api/knowledge/search', {
    method: 'POST',
    body: { query, baseId: selectedBaseId.value },
  });
}

onMounted(async () => {
  await loadBases();
  await loadDocuments();
});
</script>

<template>
  <section class="page-card">
    <h2 class="page-title">知识库</h2>
    <p class="page-desc">
      多知识库分组；普通用户只读，配置管理员可新建、上传和删除。
    </p>

    <div class="toolbar">
      <Button
        v-for="base in bases"
        :key="base.id"
        :type="base.id === selectedBaseId ? 'primary' : 'default'"
        @click="selectBase(base.id)"
      >
        {{ base.name }}
        <Tag v-if="base.default_flag" color="blue">默认</Tag>
        <span class="message-meta">{{ base.document_count }}</span>
      </Button>
    </div>

    <div v-if="isAdmin" class="toolbar">
      <Input v-model:value="newBaseName" placeholder="新建知识库名称" />
      <Button @click="createBase">新建知识库</Button>
    </div>

    <div class="toolbar">
      <Input v-model:value="keyword" allow-clear placeholder="搜索当前知识库文档" />
      <template v-if="isAdmin">
        <input ref="fileInput" type="file" accept=".txt,.md,.pdf" />
        <Button :loading="uploading" type="primary" @click="upload">
          上传到「{{ selectedBase?.name || '-' }}」
        </Button>
      </template>
    </div>

    <table class="table">
      <thead>
        <tr>
          <th>ID</th>
          <th>标题</th>
          <th>文件</th>
          <th>片段数</th>
          <th>上传时间</th>
          <th v-if="isAdmin">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="doc in filteredDocuments" :key="doc.id">
          <td>{{ doc.id }}</td>
          <td>{{ doc.title }}</td>
          <td>{{ doc.file_name }}</td>
          <td>{{ doc.chunk_count }}</td>
          <td>{{ doc.created_at }}</td>
          <td v-if="isAdmin">
            <Button danger size="small" @click="remove(doc.id)">删除</Button>
          </td>
        </tr>
        <tr v-if="filteredDocuments.length === 0">
          <td :colspan="isAdmin ? 6 : 5" class="empty">当前知识库暂无文档</td>
        </tr>
      </tbody>
    </table>

    <div class="toolbar" style="margin-top: 16px;">
      <Input v-model:value="searchQuery" placeholder="检索测试，例如：新增订单" />
      <Button type="primary" @click="search">检索</Button>
    </div>
    <div v-if="searchResults.length === 0" class="empty">暂无检索结果</div>
    <div v-for="citation in searchResults" :key="citation.id" class="tool-line">
      <strong>[{{ citation.id }}] {{ citation.documentTitle }}</strong>
      <Tag>{{ citation.sectionPath }}</Tag>
      <pre class="citation-content">{{ citation.content }}</pre>
    </div>
  </section>
</template>
