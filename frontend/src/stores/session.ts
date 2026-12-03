import { computed, ref } from 'vue';
import { defineStore } from 'pinia';

import { api } from '../api/client';

interface LoginResponse {
  token: string;
  username: string;
  role: string;
}

interface MeResponse {
  username: string;
  role: string;
}

export const useSessionStore = defineStore('session', () => {
  const token = ref(localStorage.getItem('ai-learn-token') || '');
  const username = ref('');
  const role = ref('');
  const isAdmin = computed(() => role.value === 'ADMIN');

  async function login(user: string, password: string): Promise<void> {
    const data = await api<LoginResponse>('/api/auth/login', {
      method: 'POST',
      body: { username: user, password },
    });
    token.value = data.token;
    username.value = data.username;
    role.value = data.role;
    localStorage.setItem('ai-learn-token', data.token);
  }

  async function boot(): Promise<boolean> {
    if (!token.value) {
      return false;
    }
    try {
      const me = await api<MeResponse>('/api/auth/me');
      username.value = me.username;
      role.value = me.role;
      return true;
    } catch {
      logout();
      return false;
    }
  }

  function logout(): void {
    token.value = '';
    username.value = '';
    role.value = '';
    localStorage.removeItem('ai-learn-token');
  }

  return {
    token,
    username,
    role,
    isAdmin,
    login,
    boot,
    logout,
  };
});
