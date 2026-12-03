<script setup lang="ts">
import { Select } from 'ant-design-vue';
import { storeToRefs } from 'pinia';
import { RouterLink, RouterView } from 'vue-router';

import type { PrototypeRole } from './stores/session';

import { useSessionStore } from './stores/session';

const session = useSessionStore();
const { role } = storeToRefs(session);

const roleOptions = [
  { label: '普通用户', value: 'USER' },
  { label: '配置管理员', value: 'ADMIN' },
];

function onRoleChange(value: unknown): void {
  session.setRole(value as PrototypeRole);
}
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <strong>ai-learn 原型</strong>
      <span class="app-hint">Mock only · 不接生产接口</span>
      <div class="role-switch">
        <span>当前角色</span>
        <Select
          :model-value="role"
          :options="roleOptions"
          @update:model-value="onRoleChange"
        />
      </div>
    </header>
    <nav class="app-nav">
      <RouterLink to="/chat">对话</RouterLink>
      <RouterLink to="/knowledge">知识库</RouterLink>
      <RouterLink to="/tools">工具演示</RouterLink>
    </nav>
    <main class="app-main">
      <RouterView />
    </main>
  </div>
</template>
