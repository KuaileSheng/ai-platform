import { createRouter, createWebHistory } from 'vue-router';

import ChatPage from '../pages/ChatPage.vue';
import KnowledgePage from '../pages/KnowledgePage.vue';
import ToolDemoPage from '../pages/ToolDemoPage.vue';

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/chat' },
    { path: '/chat', name: 'chat', component: ChatPage },
    { path: '/knowledge', name: 'knowledge', component: KnowledgePage },
    { path: '/tools', name: 'tools', component: ToolDemoPage },
  ],
});

export default router;
