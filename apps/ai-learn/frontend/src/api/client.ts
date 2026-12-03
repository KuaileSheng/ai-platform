import { createAiClient } from '@ai-platform/request';

/**
 * ai-learn 的请求客户端：通用请求、SSE、401 处理由框架前端包提供，
 * 这里只绑定业务 token 键。
 */
export const client = createAiClient({ tokenKey: 'ai-learn-token' });

export const { api, streamChat } = client;

export type { AiChatEvent as ChatEvent, AiRequestConfig as ApiOptions } from '@ai-platform/request';
export { AiRequestError as ApiError } from '@ai-platform/request';
