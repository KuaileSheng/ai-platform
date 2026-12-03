import { createRouter, createWebHistory } from 'vue-router';

import { useSessionStore } from '../stores/session';
import ChatPage from '../pages/ChatPage.vue';
import KnowledgePage from '../pages/KnowledgePage.vue';
import LoginPage from '../pages/LoginPage.vue';
import SettingsPage from '../pages/SettingsPage.vue';

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/chat' },
    { path: '/login', name: 'login', component: LoginPage },
    { path: '/chat', name: 'chat', component: ChatPage, meta: { auth: true } },
    { path: '/knowledge', name: 'knowledge', component: KnowledgePage, meta: { auth: true } },
    {
      path: '/settings',
      name: 'settings',
      component: SettingsPage,
      meta: { auth: true, admin: true },
    },
  ],
});

router.beforeEach(async (to) => {
  const session = useSessionStore();
  if (to.meta.auth && !session.token) {
    return { name: 'login', query: { redirect: to.fullPath } };
  }
  if (to.meta.auth && session.token && !session.username) {
    const ok = await session.boot();
    if (!ok) {
      return { name: 'login' };
    }
  }
  if (to.meta.admin && !session.isAdmin) {
    return { name: 'chat' };
  }
  if (to.name === 'login' && session.token) {
    return { name: 'chat' };
  }
  return true;
});

export default router;
