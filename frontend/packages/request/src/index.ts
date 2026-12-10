export interface AiRequestOptions {
  /** 请求前缀，默认空，交给网关或 Vite 代理。 */
  baseUrl?: string;
  /** Token 存储键，默认 ai-platform-token。 */
  tokenKey?: string;
  /** 401 时回调；默认清理 token。 */
  onUnauthorized?: () => void;
}

export interface AiRequestConfig {
  method?: string;
  body?: BodyInit | Record<string, unknown>;
  headers?: Record<string, string>;
}

export interface AiChatEvent {
  name: string;
  data: Record<string, unknown>;
}

/** 通用流式事件，和聊天事件结构一致。 */
export type AiStreamEvent = AiChatEvent;

export class AiRequestError extends Error {
  status: number;

  constructor(message: string, status: number) {
    super(message);
    this.status = status;
  }
}

export interface AiClient {
  api<T>(path: string, config?: AiRequestConfig): Promise<T>;
  stream(
    path: string,
    payload: Record<string, unknown>,
    onEvent: (event: AiStreamEvent) => void,
  ): Promise<void>;
  streamChat(
    payload: Record<string, unknown>,
    onEvent: (event: AiChatEvent) => void,
  ): Promise<void>;
  token(): string;
}

export function createAiClient(options: AiRequestOptions = {}): AiClient {
  const baseUrl = (options.baseUrl || '').replace(/\/+$/u, '');
  const tokenKey = options.tokenKey || 'ai-platform-token';

  const token = (): string => localStorage.getItem(tokenKey) || '';
  const authHeaders = (): Record<string, string> => {
    const value = token();
    return value ? { 'X-Auth-Token': value } : {};
  };
  const handleUnauthorized = (): void => {
    localStorage.removeItem(tokenKey);
    options.onUnauthorized?.();
  };

  async function api<T>(path: string, config: AiRequestConfig = {}): Promise<T> {
    const headers: Record<string, string> = {
      ...authHeaders(),
      ...(config.headers || {}),
    };
    let body = config.body;
    if (body && !(body instanceof FormData) && typeof body !== 'string') {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(body);
    }
    const response = await fetch(`${baseUrl}${path}`, {
      method: config.method || 'GET',
      headers,
      body: body as BodyInit | undefined,
    });
    if (response.status === 401) {
      const text = await response.text();
      let message = '登录已过期，请重新登录';
      try {
        const errorBody = JSON.parse(text) as { message?: string; error?: string };
        message = errorBody.message || errorBody.error || message;
      } catch {
        // 非 JSON 响应保持默认提示。
      }
      handleUnauthorized();
      throw new AiRequestError(message, 401);
    }
    const text = await response.text();
    let data: unknown = null;
    try {
      data = text ? JSON.parse(text) : null;
    } catch {
      data = text;
    }
    if (!response.ok) {
      const message =
        (data as { error?: string } | null)?.error || `请求失败：${response.status}`;
      throw new AiRequestError(message, response.status);
    }
    return data as T;
  }

  async function stream(
    path: string,
    payload: Record<string, unknown>,
    onEvent: (event: AiStreamEvent) => void,
  ): Promise<void> {
    const response = await fetch(`${baseUrl}${path}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...authHeaders(),
      },
      body: JSON.stringify(payload),
    });
    if (response.status === 401) {
      handleUnauthorized();
      throw new AiRequestError('登录已过期，请重新登录', 401);
    }
    if (!response.ok || !response.body) {
      const text = await response.text();
      let message = `请求失败：${response.status}`;
      try {
        const errorBody = JSON.parse(text) as { message?: string; error?: string };
        message = errorBody.message || errorBody.error || message;
      } catch {
        message = text || message;
      }
      throw new AiRequestError(message, response.status);
    }

    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    for (;;) {
      const { done, value } = await reader.read();
      if (done) {
        break;
      }
      buffer += decoder.decode(value, { stream: true });
      buffer = buffer.replace(/\r\n/gu, '\n');
      const blocks = buffer.split('\n\n');
      buffer = blocks.pop() || '';
      for (const block of blocks) {
        let name = '';
        let data = '';
        for (const line of block.split('\n')) {
          if (line.startsWith('event:')) {
            name = line.slice(6).trim();
          } else if (line.startsWith('data:')) {
            data += line.slice(5).trim();
          }
        }
        if (name) {
          onEvent({ name, data: data ? JSON.parse(data) : {} });
        }
      }
    }
  }

  async function streamChat(
    payload: Record<string, unknown>,
    onEvent: (event: AiChatEvent) => void,
  ): Promise<void> {
    await stream('/api/chat/stream', payload, onEvent);
  }

  return { api, stream, streamChat, token };
}
