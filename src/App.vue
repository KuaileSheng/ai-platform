<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router';
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <strong>ai-learn 原型</strong>
      <span class="app-hint">Mock only · 不接生产接口</span>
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
