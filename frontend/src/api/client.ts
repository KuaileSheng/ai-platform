export interface ApiOptions {
  method?: string;
  body?: BodyInit | Record<string, unknown>;
  headers?: Record<string, string>;
}

export class ApiError extends Error {
  status: number;

  constructor(message: string, status: number) {
    super(message);
    this.status = status;
  }
}

function authHeaders(): Record<string, string> {
  const token = localStorage.getItem('ai-learn-token');
  return token ? { 'X-Auth-Token': token } : {};
}

export async function api<T>(path: string, options: ApiOptions = {}): Promise<T> {
  const headers: Record<string, string> = {
    ...authHeaders(),
    ...(options.headers || {}),
  };
  let body = options.body;
  if (body && !(body instanceof FormData) && typeof body !== 'string') {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(body);
  }
  const response = await fetch(path, {
    method: options.method || 'GET',
    headers,
    body: body as BodyInit | undefined,
  });
  if (response.status === 401) {
    localStorage.removeItem('ai-learn-token');
    throw new ApiError('登录已过期，请重新登录', 401);
  }
  const text = await response.text();
  let data: unknown = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  if (!response.ok) {
    const message = (data as { error?: string } | null)?.error || `请求失败：${response.status}`;
    throw new ApiError(message, response.status);
  }
  return data as T;
}

export interface ChatEvent {
  name: string;
  data: Record<string, unknown>;
}

export async function streamChat(
  payload: Record<string, unknown>,
  onEvent: (event: ChatEvent) => void,
): Promise<void> {
  const response = await fetch('/api/chat/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...authHeaders(),
    },
    body: JSON.stringify(payload),
  });
  if (response.status === 401) {
    localStorage.removeItem('ai-learn-token');
    throw new ApiError('登录已过期，请重新登录', 401);
  }
  if (!response.ok || !response.body) {
    const text = await response.text();
    let message = `请求失败：${response.status}`;
    try {
      message = (JSON.parse(text) as { error?: string }).error || message;
    } catch {
      message = text || message;
    }
    throw new ApiError(message, response.status);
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
