import { fileURLToPath, URL } from 'node:url';

import vue from '@vitejs/plugin-vue';
import { defineConfig, loadEnv } from 'vite';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const target = env.VITE_API_TARGET || 'http://127.0.0.1:8081';
  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@ai-platform/request': fileURLToPath(
          new URL('../../../frontend/packages/request/src/index.ts', import.meta.url),
        ),
      },
      dedupe: ['vue', 'ant-design-vue'],
    },
    server: {
      port: 5176,
      proxy: {
        '/api': {
          target,
          changeOrigin: true,
        },
      },
    },
  };
});
