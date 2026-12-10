<script setup lang="ts">
import type { AiStreamEvent } from '@ai-platform/request';
import { Alert, Button, Card, Input, Select, Space, Table, Tag } from 'ant-design-vue';
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';

import { api, stream, TOKEN_KEY } from './api/client';
import ChartPanel from './components/ChartPanel.vue';

interface LoginResponse {
  token: string;
  username: string;
  role: string;
}

interface ColumnInfo {
  name: string;
  type: string;
}

interface MetricInfo {
  code: string;
  name: string;
}

interface PlanData {
  tables?: string[];
  metrics?: MetricInfo[];
  dimensions?: Array<{ code: string; name: string }>;
  confidence?: string;
  ambiguityReasons?: string[];
  reason?: string;
}

interface RowData {
  [key: string]: unknown;
}

const username = ref('demo');
const password = ref('demo123');
const loggedIn = ref(Boolean(localStorage.getItem(TOKEN_KEY)));
const loginLoading = ref(false);
const loginError = ref('');

const question = ref('昨天各工厂的产量是多少？');
const datasourceCode = ref('demo');
const sessionId = ref<number | null>(null);
const loading = ref(false);

const plan = ref<PlanData>({});
const sql = ref('');
const attempt = ref(0);
const explanation = ref('');
const guard = ref<Record<string, unknown>>({});
const columns = ref<ColumnInfo[]>([]);
const rows = ref<RowData[]>([]);
const truncated = ref(false);
const summary = ref('');
const assumptions = ref<string[]>([]);
const chart = ref<Record<string, unknown> | null>(null);
const clarification = ref('');
const error = ref<Record<string, unknown> | null>(null);
const audit = ref<Record<string, unknown>>({});
const eventLog = ref<string[]>([]);

const tableColumns = computed(() =>
  columns.value.map((column) => ({
    title: column.name,
    dataIndex: column.name,
    key: column.name,
  })),
);
const tableData = computed(() =>
  rows.value.map((row, index) => ({ ...row, key: index })),
);
const confidenceColor = computed(() => {
  if (plan.value.confidence === 'HIGH') {
    return 'green';
  }
  if (plan.value.confidence === 'MEDIUM') {
    return 'orange';
  }
  return 'red';
});
const showChart = computed(() => {
  const type = (chart.value as { type?: string } | null)?.type;
  return Boolean(chart.value && rows.value.length
    && (type === 'bar' || type === 'line' || type === 'pie'));
});

async function login(): Promise<void> {
  if (loginLoading.value) {
    return;
  }
  loginError.value = '';
  loginLoading.value = true;
  try {
    const result = await api<LoginResponse>('/api/auth/login', {
      method: 'POST',
      body: { username: username.value, password: password.value },
    });
    localStorage.setItem(TOKEN_KEY, result.token);
    loggedIn.value = true;
  } catch (exception) {
    loginError.value = (exception as Error).message;
  } finally {
    loginLoading.value = false;
  }
}

async function logout(): Promise<void> {
  try {
    await api('/api/auth/logout', { method: 'POST' });
  } catch {
    // 本地退出即可
  }
  localStorage.removeItem(TOKEN_KEY);
  loggedIn.value = false;
  sessionId.value = null;
  resetResult();
  eventLog.value = [];
}

function handleUnauthorized(): void {
  localStorage.removeItem(TOKEN_KEY);
  loggedIn.value = false;
  sessionId.value = null;
  resetResult();
}

onMounted(() => {
  window.addEventListener('ai-query-unauthorized', handleUnauthorized);
});

onBeforeUnmount(() => {
  window.removeEventListener('ai-query-unauthorized', handleUnauthorized);
});

function newSession(): void {
  if (loading.value) {
    return;
  }
  sessionId.value = null;
  resetResult();
}

function resetResult(): void {
  plan.value = {};
  sql.value = '';
  attempt.value = 0;
  explanation.value = '';
  guard.value = {};
  columns.value = [];
  rows.value = [];
  truncated.value = false;
  summary.value = '';
  assumptions.value = [];
  chart.value = null;
  clarification.value = '';
  error.value = null;
  audit.value = {};
  eventLog.value = [];
}

function handleEvent(event: AiStreamEvent): void {
  eventLog.value.push(event.name);
  const data = event.data as Record<string, unknown>;
  switch (event.name) {
    case 'session':
      sessionId.value = Number(data.sessionId) || null;
      break;
    case 'plan':
      plan.value = data as PlanData;
      break;
    case 'sql':
      sql.value = String(data.sql ?? '');
      attempt.value = Number(data.attempt ?? 0);
      explanation.value = String(data.explanation ?? '');
      break;
    case 'guard':
      guard.value = data as Record<string, unknown>;
      break;
    case 'rows':
      columns.value = (data.columns ?? []) as ColumnInfo[];
      rows.value = (data.rows ?? []) as RowData[];
      truncated.value = Boolean(data.truncated);
      break;
    case 'chart':
      chart.value = data as Record<string, unknown>;
      break;
    case 'summary':
      summary.value = String(data.content ?? '');
      assumptions.value = (data.assumptions ?? []) as string[];
      break;
    case 'clarify':
      clarification.value = String(data.question ?? '');
      break;
    case 'audit':
      audit.value = data as Record<string, unknown>;
      break;
    case 'error':
      error.value = data as Record<string, unknown>;
      break;
    case 'done':
      loading.value = false;
      break;
    default:
      break;
  }
}

async function ask(): Promise<void> {
  if (!question.value.trim() || loading.value) {
    return;
  }
  resetResult();
  loading.value = true;
  try {
    await stream(
      '/api/query/stream',
      {
        sessionId: sessionId.value ?? undefined,
        datasourceCode: datasourceCode.value,
        question: question.value.trim(),
      },
      handleEvent,
    );
  } catch (exception) {
    error.value = {
      errorCode: 'REQUEST_FAILED',
      message: (exception as Error).message,
    };
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="page">
    <Card v-if="!loggedIn" class="login-card" title="AI Query · 登录">
      <Space direction="vertical" size="middle" style="width: 100%">
        <Input v-model:value="username" placeholder="用户名" />
        <Input v-model:value="password" type="password" placeholder="密码" @press-enter="login" />
        <Alert v-if="loginError" type="error" :message="loginError" show-icon />
        <Button type="primary" block :loading="loginLoading" @click="login">登录</Button>
        <div class="hint">演示账号：demo / demo123，viewer2 / viewer2123，admin / admin123</div>
      </Space>
    </Card>

    <template v-else>
      <header class="header">
        <div>
          <h1>AI Query · 自然语言取数</h1>
          <div class="hint">模型只负责翻译 SQL，护栏、只读执行和 RLS 由服务端保证。</div>
        </div>
        <Space>
          <Tag color="blue">{{ datasourceCode }}</Tag>
          <Tag v-if="sessionId" color="purple">会话 {{ sessionId }}</Tag>
          <Button size="small" @click="newSession">新会话</Button>
          <Button size="small" @click="logout">退出</Button>
        </Space>
      </header>

      <Card class="query-card">
        <Space direction="vertical" size="middle" style="width: 100%">
          <Space>
            <span>数据源</span>
            <Select
              v-model:value="datasourceCode"
              style="width: 160px"
              :options="[{ value: 'demo', label: 'demo' }]"
            />
          </Space>
          <Input.TextArea
            v-model:value="question"
            :rows="3"
            placeholder="例如：昨天各工厂的产量是多少？"
          />
          <Space>
            <Button type="primary" :loading="loading" @click="ask">取数</Button>
            <span class="hint">事件：{{ eventLog.join(' → ') }}</span>
          </Space>
        </Space>
      </Card>

      <Alert v-if="error" type="error" show-icon class="block">
        <template #message>{{ error.errorCode }}</template>
        <template #description>{{ error.message }}</template>
      </Alert>

      <Alert v-if="clarification" type="warning" show-icon class="block" message="需要澄清">
        <template #description>{{ clarification }}</template>
      </Alert>

      <Card v-if="plan.tables?.length" class="block" title="理解">
        <Space wrap>
          <Tag :color="confidenceColor">置信度 {{ plan.confidence }}</Tag>
          <Tag v-for="table in plan.tables" :key="table">{{ table }}</Tag>
        </Space>
        <div v-if="plan.metrics?.length" class="line">
          指标：
          <Tag v-for="metric in plan.metrics" :key="metric.code">{{ metric.name }}</Tag>
        </div>
        <div v-if="plan.ambiguityReasons?.length" class="line warning">
          {{ plan.ambiguityReasons.join('；') }}
        </div>
        <div class="hint">{{ plan.reason }}</div>
      </Card>

      <Card v-if="sql" class="block" title="SQL">
        <div class="line">
          <Tag>第 {{ attempt }} 次生成</Tag>
          <Tag v-if="guard.decision === 'ALLOW'" color="green">护栏通过</Tag>
        </div>
        <pre class="sql">{{ sql }}</pre>
        <div v-if="explanation" class="hint">{{ explanation }}</div>
      </Card>

      <Card v-if="columns.length" class="block" title="结果">
        <div v-if="truncated" class="warning">结果已截断，只展示服务端允许返回的行。</div>
        <Table
          :columns="tableColumns"
          :data-source="tableData"
          :pagination="false"
          size="small"
          bordered
        />
      </Card>

      <Card v-if="showChart" class="block" title="图表">
        <ChartPanel :chart="chart || {}" :rows="rows" />
      </Card>

      <Card v-if="summary" class="block" title="结论">
        <div>{{ summary }}</div>
        <ul v-if="assumptions.length" class="assumptions">
          <li v-for="(item, index) in assumptions" :key="`${index}-${item}`">{{ item }}</li>
        </ul>
      </Card>

      <Card v-if="audit.turnId" class="block" title="审计">
        <Space wrap>
          <Tag>turn {{ audit.turnId }}</Tag>
          <Tag>耗时 {{ audit.durationMs }} ms</Tag>
          <Tag v-if="audit.rowCount !== undefined">行数 {{ audit.rowCount }}</Tag>
        </Space>
      </Card>
    </template>
  </div>
</template>
