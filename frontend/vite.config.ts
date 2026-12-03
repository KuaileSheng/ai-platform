import { fileURLToPath, URL } from 'node:url';

import vue from '@vitejs/plugin-vue';
import { defineConfig, loadEnv } from 'vite';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '');
  const target = env.VITE_API_TARGET || 'http://localhost:8080';
  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@ai-platform/request': fileURLToPath(
          new URL('../../ai-platform-front/packages/request/src/index.ts', import.meta.url),
        ),
        '@ai-platform/chat': fileURLToPath(
          new URL('../../ai-platform-front/packages/chat/src/index.ts', import.meta.url),
        ),
      },
      dedupe: ['vue', 'ant-design-vue'],
    },
    server: {
      port: 5175,
      proxy: {
        '/api': { target, changeOrigin: true },
        // 学习中心由后端静态资源提供，开发环境透传过去。
        '/learning.html': { target, changeOrigin: true },
        '/learning.js': { target, changeOrigin: true },
        '/learning.css': { target, changeOrigin: true },
        '/learning-path.json': { target, changeOrigin: true },
        '/style.css': { target, changeOrigin: true },
      },
    },
  };
});
