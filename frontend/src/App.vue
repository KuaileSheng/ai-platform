<script setup lang="ts">
import { Button, Tag } from 'ant-design-vue';
import { storeToRefs } from 'pinia';
import { useRouter } from 'vue-router';

import { useSessionStore } from './stores/session';

const session = useSessionStore();
const { isAdmin, username } = storeToRefs(session);
const router = useRouter();

function logout(): void {
  session.logout();
  void router.push('/login');
}
</script>

<template>
  <div class="app-shell">
    <header class="topbar">
      <div class="brand">ai-learn</div>
      <nav v-if="session.token" class="nav">
        <RouterLink to="/chat">对话</RouterLink>
        <RouterLink to="/knowledge">知识库</RouterLink>
        <a href="/learning.html" target="_blank" rel="noopener noreferrer">学习</a>
        <RouterLink v-if="isAdmin" to="/settings">设置</RouterLink>
      </nav>
      <div class="account">
        <Tag :color="isAdmin ? 'green' : 'blue'">
          {{ isAdmin ? '配置管理员' : '普通用户' }}
        </Tag>
        <span>{{ username }}</span>
        <Button v-if="session.token" size="small" @click="logout">退出</Button>
      </div>
    </header>
    <main class="main">
      <RouterView />
    </main>
  </div>
</template>
