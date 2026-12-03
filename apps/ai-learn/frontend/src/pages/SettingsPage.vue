<script setup lang="ts">
import { Button, Input, Select } from 'ant-design-vue';
import { onMounted, ref } from 'vue';

import { api } from '../api/client';

interface ProviderView {
  providerName: string;
  providerCode: string;
  apiType: string;
  baseUrl: string;
  hasApiKey: boolean;
  model: string;
  maxOutputTokens: number;
}

interface Expert {
  id: number;
  code: string;
  name: string;
  description?: string;
  systemPrompt?: string;
}

const provider = ref<ProviderView>();
const providerName = ref('');
const apiType = ref('openai');
const baseUrl = ref('');
const apiKey = ref('');
const model = ref('');
const maxOutputTokens = ref(2048);
const testResult = ref('');
const saving = ref(false);

const experts = ref<Expert[]>([]);
const selectedExpertId = ref<number | null>(null);
const expertName = ref('');
const expertDescription = ref('');
const expertPrompt = ref('');
const expertStatus = ref('');

async function loadProvider(): Promise<void> {
  const data = await api<ProviderView>('/api/settings/provider');
  provider.value = data;
  providerName.value = data.providerName;
  apiType.value = data.apiType;
  baseUrl.value = data.baseUrl;
  model.value = data.model;
  maxOutputTokens.value = data.maxOutputTokens;
}

async function loadExperts(): Promise<void> {
  experts.value = await api<Expert[]>('/api/experts');
  if (experts.value[0]) {
    selectExpert(experts.value[0].id);
  }
}

function selectExpert(id: number): void {
  const expert = experts.value.find((item) => item.id === id);
  if (!expert) {
    return;
  }
  selectedExpertId.value = id;
  expertName.value = expert.name;
  expertDescription.value = expert.description || '';
  expertPrompt.value = expert.systemPrompt || '';
}

function providerPayload(): Record<string, unknown> {
  return {
    providerName: providerName.value,
    apiType: apiType.value,
    baseUrl: baseUrl.value,
    apiKey: apiKey.value,
    model: model.value,
    maxOutputTokens: maxOutputTokens.value,
  };
}

async function saveProvider(): Promise<void> {
  saving.value = true;
  testResult.value = '';
  try {
    await api('/api/settings/provider', {
      method: 'POST',
      body: providerPayload(),
    });
    testResult.value = '已保存';
    await loadProvider();
  } catch (exception) {
    testResult.value = (exception as Error).message;
  } finally {
    saving.value = false;
  }
}

async function testProvider(): Promise<void> {
  saving.value = true;
  testResult.value = '测试中…';
  try {
    const result = await api<{
      ok: boolean;
      latencyMs?: number;
      reply?: string;
      model?: string;
      error?: string;
    }>('/api/settings/provider/test', {
      method: 'POST',
      body: providerPayload(),
    });
    testResult.value = result.ok
      ? `连接成功：${result.model}，${result.latencyMs}ms，返回 ${result.reply}`
      : result.error || '连接失败';
  } catch (exception) {
    testResult.value = (exception as Error).message;
  } finally {
    saving.value = false;
  }
}

async function saveExpert(): Promise<void> {
  if (!selectedExpertId.value) {
    return;
  }
  expertStatus.value = '保存中…';
  try {
    await api(`/api/experts/${selectedExpertId.value}`, {
      method: 'POST',
      body: {
        name: expertName.value,
        description: expertDescription.value,
        systemPrompt: expertPrompt.value,
        providerCode: null,
        modelName: null,
      },
    });
    expertStatus.value = '专家已保存';
    await loadExperts();
  } catch (exception) {
    expertStatus.value = (exception as Error).message;
  }
}

onMounted(async () => {
  await Promise.all([loadProvider(), loadExperts()]);
});
</script>

<template>
  <div style="display: grid; gap: 16px;">
    <section class="page-card">
      <h2 class="page-title">模型供应商</h2>
      <p class="page-desc">密钥不会回显；留空保存时沿用原密钥。</p>
      <div style="display: grid; gap: 10px; max-width: 560px;">
        <Input v-model:value="providerName" addon-before="供应商" />
        <Select
          v-model:value="apiType"
          :options="[
            { label: 'OpenAI 兼容', value: 'openai' },
            { label: 'Anthropic', value: 'anthropic' },
          ]"
        />
        <Input v-model:value="baseUrl" addon-before="Base URL" />
        <Input v-model:value="model" addon-before="模型" />
        <Input
          v-model:value="apiKey"
          addon-before="API Key"
          placeholder="留空沿用原密钥"
          type="password"
        />
        <Input v-model:value="maxOutputTokens" addon-before="最大输出" type="number" />
        <div class="toolbar">
          <Button :loading="saving" type="primary" @click="saveProvider">保存</Button>
          <Button :loading="saving" @click="testProvider">测试连接</Button>
        </div>
        <p v-if="testResult" class="message-meta">{{ testResult }}</p>
      </div>
    </section>

    <section class="page-card">
      <h2 class="page-title">专家</h2>
      <p class="page-desc">维护系统提示词、说明和工具范围。</p>
      <div style="display: grid; gap: 10px; max-width: 720px;">
        <Select
          :model-value="selectedExpertId ?? undefined"
          :options="experts.map((item) => ({ label: item.name, value: item.id }))"
          @update:model-value="(value: unknown) => selectExpert(Number(value))"
        />
        <Input v-model:value="expertName" addon-before="名称" />
        <Input v-model:value="expertDescription" addon-before="说明" />
        <Input.TextArea v-model:value="expertPrompt" :rows="6" placeholder="系统提示词" />
        <div class="toolbar">
          <Button type="primary" @click="saveExpert">保存专家</Button>
        </div>
        <p v-if="expertStatus" class="message-meta">{{ expertStatus }}</p>
      </div>
    </section>
  </div>
</template>
