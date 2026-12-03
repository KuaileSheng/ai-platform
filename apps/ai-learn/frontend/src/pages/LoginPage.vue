<script setup lang="ts">
import { Button, Input } from 'ant-design-vue';
import { ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { useSessionStore } from '../stores/session';

const session = useSessionStore();
const router = useRouter();
const route = useRoute();
const username = ref('demo');
const password = ref('demo123');
const error = ref('');
const loading = ref(false);

async function submit(): Promise<void> {
  if (!username.value.trim()) {
    error.value = '请输入用户名';
    return;
  }
  loading.value = true;
  error.value = '';
  try {
    await session.login(username.value.trim(), password.value);
    const redirect = typeof route.query.redirect === 'string'
      ? route.query.redirect
      : '/chat';
    await router.replace(redirect);
  } catch (exception) {
    error.value = (exception as Error).message;
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <section class="page-card" style="max-width: 420px; margin: 60px auto;">
    <h2 class="page-title">登录 ai-learn</h2>
    <p class="page-desc">普通用户 demo / demo123；配置管理员 admin / admin123。</p>
    <div style="display: grid; gap: 12px;">
      <Input v-model:value="username" placeholder="用户名" @press-enter="submit" />
      <Input
        v-model:value="password"
        placeholder="密码"
        type="password"
        @press-enter="submit"
      />
      <Button :loading="loading" type="primary" block @click="submit">登录</Button>
      <p v-if="error" style="color: #b23b3b; margin: 0;">{{ error }}</p>
    </div>
  </section>
</template>
