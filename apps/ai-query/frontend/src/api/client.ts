import { createAiClient } from '@ai-platform/request';

export const TOKEN_KEY = 'ai-query-token';

export const client = createAiClient({
  tokenKey: TOKEN_KEY,
  onUnauthorized: () => {
    window.dispatchEvent(new Event('ai-query-unauthorized'));
  },
});

export const { api, stream } = client;
