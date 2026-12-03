const state = {
  token: localStorage.getItem('ai-learn-token') || '',
  username: '',
  role: '',
  currentSessionId: null,
  currentExpertId: null,
  currentBaseId: null,
  streaming: false,
  stream: null,
};

const $ = (id) => document.getElementById(id);

async function api(path, options = {}) {
  const headers = new Headers(options.headers || {});
  if (state.token) {
    headers.set('X-Auth-Token', state.token);
  }
  if (options.body && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }
  const response = await fetch(path, {...options, headers});
  if (response.status === 401) {
    logout();
    throw new Error('登录已过期，请重新登录');
  }
  const text = await response.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  if (!response.ok) {
    throw new Error((data && data.error) || `请求失败：${response.status}`);
  }
  return data;
}

function toast(message) {
  const el = $('toast');
  el.textContent = message;
  el.classList.remove('hidden');
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => el.classList.add('hidden'), 2600);
}

function showLogin() {
  $('login-view').classList.remove('hidden');
  $('app-view').classList.add('hidden');
}

function showApp() {
  $('login-view').classList.add('hidden');
  $('app-view').classList.remove('hidden');
  const isAdmin = state.role === 'ADMIN';
  $('current-user').textContent = state.username;
  $('current-role').textContent = isAdmin ? '配置管理员' : '普通用户';
  document.querySelectorAll('[data-admin-only]').forEach((el) => {
    el.classList.toggle('hidden', !isAdmin);
  });
}

function logout() {
  state.token = '';
  state.username = '';
  state.role = '';
  state.currentSessionId = null;
  localStorage.removeItem('ai-learn-token');
  showLogin();
}

async function boot() {
  if (!state.token) {
    showLogin();
    return;
  }
  try {
    const me = await api('/api/auth/me');
    state.username = me.username;
    state.role = me.role || '';
    showApp();
    await loadBases();
    const adminTasks = state.role === 'ADMIN'
      ? [loadProviderView()]
      : [];
    await Promise.all([loadExperts(), loadDocuments(), ...adminTasks]);
    await loadSessions();
  } catch (error) {
    toast(error.message);
    showLogin();
  }
}

/* ---------- 登录 ---------- */

$('login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  $('login-error').textContent = '';
  try {
    const response = await fetch('/api/auth/login', {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({
        username: $('login-username').value.trim(),
        password: $('login-password').value,
      }),
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
      throw new Error(data.error || '登录失败');
    }
    state.token = data.token;
    state.username = data.username;
    state.role = data.role || '';
    localStorage.setItem('ai-learn-token', state.token);
    showApp();
    await boot();
  } catch (error) {
    $('login-error').textContent = error.message;
  }
});

$('logout-btn').addEventListener('click', async () => {
  try {
    await api('/api/auth/logout', {method: 'POST'});
  } catch {
    // 本地退出不依赖服务端结果。
  }
  logout();
});

/* ---------- Tab ---------- */

document.querySelectorAll('.tab').forEach((tab) => {
  tab.addEventListener('click', () => {
    document.querySelectorAll('.tab').forEach((item) => item.classList.remove('active'));
    document.querySelectorAll('.tab-panel').forEach((panel) => panel.classList.add('hidden'));
    tab.classList.add('active');
    $(`tab-${tab.dataset.tab}`).classList.remove('hidden');
    if (tab.dataset.tab === 'knowledge') loadDocuments();
    if (tab.dataset.tab === 'settings') loadProviderView();
  });
});

/* ---------- 专家与模型 ---------- */

async function loadExperts() {
  const experts = await api('/api/experts');
  const select = $('expert-select');
  select.innerHTML = '';
  experts.filter((expert) => expert.status === 1).forEach((expert) => {
    const option = document.createElement('option');
    option.value = expert.id;
    option.textContent = expert.name;
    select.appendChild(option);
  });
  state.currentExpertId = select.value ? Number(select.value) : null;

  const detail = experts.find((expert) => String(expert.id) === String(state.currentExpertId));
  if (detail) {
    $('expert-name').value = detail.name || '';
    $('expert-description').value = detail.description || '';
    $('expert-prompt').value = detail.systemPrompt || '';
  }
}

async function loadProviderView() {
  try {
    const view = await api('/api/settings/provider');
    $('provider-name').value = view.providerName || '';
    $('provider-api-type').value = view.apiType || 'openai';
    $('provider-base-url').value = view.baseUrl || '';
    $('provider-model').value = view.model || '';
    $('provider-max-tokens').value = view.maxOutputTokens || 2048;
    $('provider-api-key').value = '';
    $('provider-api-key').placeholder = view.hasApiKey ? '已保存，留空表示不修改' : '请输入 API Key';
    $('model-label').textContent = `模型：${view.model || '未配置'}`;
  } catch (error) {
    $('model-label').textContent = '模型：未配置';
  }
}

$('provider-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  $('provider-status').textContent = '保存中...';
  try {
    await api('/api/settings/provider', {
      method: 'POST',
      body: JSON.stringify({
        providerName: $('provider-name').value.trim(),
        apiType: $('provider-api-type').value,
        baseUrl: $('provider-base-url').value.trim(),
        apiKey: $('provider-api-key').value,
        model: $('provider-model').value.trim(),
        maxOutputTokens: Number($('provider-max-tokens').value) || 2048,
      }),
    });
    $('provider-status').textContent = '已保存';
    await loadProviderView();
    toast('模型配置已保存');
  } catch (error) {
    $('provider-status').textContent = error.message;
  }
});

$('test-provider').addEventListener('click', async () => {
  const button = $('test-provider');
  const originalText = button.textContent;
  button.disabled = true;
  button.textContent = '测试中...';
  $('provider-status').textContent = '正在请求模型，最多等待 20 秒...';
  if ($('provider-status').scrollIntoView) {
    $('provider-status').scrollIntoView({block: 'nearest'});
  }
  try {
    const result = await api('/api/settings/provider/test', {
      method: 'POST',
      body: JSON.stringify({
        providerName: $('provider-name').value.trim(),
        apiType: $('provider-api-type').value,
        baseUrl: $('provider-base-url').value.trim(),
        apiKey: $('provider-api-key').value,
        model: $('provider-model').value.trim(),
        maxOutputTokens: Number($('provider-max-tokens').value) || 2048,
      }),
    });
    if (result.ok) {
      const message = `连接成功 · ${result.model} · ${result.latencyMs}ms · 返回：${result.reply}`;
      $('provider-status').textContent = message;
      toast(message);
    } else {
      const message = `连接失败：${result.error}`;
      $('provider-status').textContent = message;
      toast(message);
    }
  } catch (error) {
    console.error('测试模型连接失败', error);
    const message = `连接失败：${error.message}`;
    $('provider-status').textContent = message;
    toast(message);
  } finally {
    button.disabled = false;
    button.textContent = originalText;
  }
});

$('expert-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  $('expert-status').textContent = '保存中...';
  try {
    await api(`/api/experts/${state.currentExpertId}`, {
      method: 'POST',
      body: JSON.stringify({
        name: $('expert-name').value.trim(),
        description: $('expert-description').value,
        systemPrompt: $('expert-prompt').value,
        providerCode: null,
        modelName: null,
      }),
    });
    $('expert-status').textContent = '已保存';
    await loadExperts();
    toast('专家配置已保存');
  } catch (error) {
    $('expert-status').textContent = error.message;
  }
});

$('expert-select').addEventListener('change', async () => {
  state.currentExpertId = Number($('expert-select').value);
  await loadExperts();
});

/* ---------- 会话 ---------- */

function renderSessions(sessions) {
  const list = $('session-list');
  list.innerHTML = '';
  sessions.forEach((session) => {
    const button = document.createElement('button');
    button.className = `session-item${String(session.id) === String(state.currentSessionId) ? ' active' : ''}`;
    button.innerHTML = `<strong></strong><span></span>`;
    button.querySelector('strong').textContent = session.title || '未命名会话';
    button.querySelector('span').textContent = formatTime(session.updated_at || session.updatedAt);
    button.addEventListener('click', () => openSession(session.id));
    list.appendChild(button);
  });
}

async function loadSessions() {
  const sessions = await api('/api/chat/sessions');
  renderSessions(sessions);
}

async function openSession(sessionId) {
  state.currentSessionId = Number(sessionId);
  const messages = await api(`/api/chat/sessions/${state.currentSessionId}/messages`);
  $('messages').innerHTML = '';
  messages.forEach((message) => {
    addMessage(message.role === 'USER' ? 'user' : 'assistant', message.content || '', {
      meta: message.error_message || message.model_name,
    });
  });
  await loadSessions();
}

$('new-session').addEventListener('click', () => {
  state.currentSessionId = null;
  $('messages').innerHTML = '<div class="empty">新对话。可以问工具类问题，也可以问知识库里的内容。</div>';
});

function formatTime(value) {
  if (!value) return '';
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString();
}

/* ---------- 对话 ---------- */

function addMessage(role, content, options = {}) {
  const wrap = document.createElement('div');
  wrap.className = `message ${role}`;
  const bubble = document.createElement('div');
  bubble.className = 'bubble';
  bubble.textContent = content;
  wrap.appendChild(bubble);

  const tools = document.createElement('div');
  tools.className = 'tool-lines';
  wrap.appendChild(tools);

  const citations = document.createElement('div');
  citations.className = 'citations';
  wrap.appendChild(citations);

  if (options.meta) {
    const meta = document.createElement('div');
    meta.className = 'meta';
    meta.textContent = options.meta;
    wrap.appendChild(meta);
  }

  $('messages').appendChild(wrap);
  $('messages').scrollTop = $('messages').scrollHeight;
  return {wrap, bubble, citations, tools};
}

function escapeHtml(value) {
  return String(value || '')
      .replaceAll('&', '&amp;')
      .replaceAll('<', '&lt;')
      .replaceAll('>', '&gt;');
}

function createSseParser(onEvent) {
  let buffer = '';
  return (chunk) => {
    buffer += chunk.replace(/\r\n/g, '\n');
    let boundary;
    while ((boundary = buffer.indexOf('\n\n')) >= 0) {
      const frame = buffer.slice(0, boundary);
      buffer = buffer.slice(boundary + 2);
      let event = 'message';
      const dataLines = [];
      frame.split('\n').forEach((line) => {
        if (line.startsWith('event:')) event = line.slice(6).trim();
        if (line.startsWith('data:')) dataLines.push(line.slice(5).trimStart());
      });
      if (!dataLines.length) continue;
      let data = dataLines.join('\n');
      try {
        data = JSON.parse(data);
      } catch {
        // 非 JSON 事件按纯文本处理。
      }
      onEvent(event, data);
    }
  };
}

$('chat-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  if (state.streaming) return;
  const input = $('chat-input');
  const content = input.value.trim();
  if (!content) return;

  input.value = '';
  state.streaming = true;
  $('send-btn').disabled = true;

  const user = addMessage('user', content);
  user.wrap.scrollIntoView({block: 'end'});
  const assistant = addMessage('assistant', '');
  const toolLines = new Map();

  const stream = {
    content: '',
    assistant,
    toolLines,
  };
  state.stream = stream;

  const parser = createSseParser((name, data) => {
    if (name === 'session') {
      state.currentSessionId = data.sessionId;
      $('model-label').textContent = `模型：${data.model || '未知'}`;
      return;
    }
    if (name === 'delta') {
      stream.content += data.content || '';
      assistant.bubble.textContent = stream.content;
      $('messages').scrollTop = $('messages').scrollHeight;
      return;
    }
    if (name === 'tool') {
      const key = data.callId ?? `${data.toolCode}-${toolLines.size}`;
      let line = toolLines.get(key);
      if (!line) {
        line = document.createElement('div');
        line.className = 'tool-line';
        assistant.wrap.insertBefore(line, assistant.citations);
        toolLines.set(key, line);
      }
      line.textContent = `工具 ${data.toolName || data.toolCode}：${data.status}${data.message ? ` · ${data.message}` : ''}`;
      if (data.confirmationId) {
        const confirmButton = document.createElement('button');
        confirmButton.className = 'primary';
        confirmButton.textContent = '确认执行';
        const cancelButton = document.createElement('button');
        cancelButton.className = 'ghost';
        cancelButton.textContent = '取消';
        const confirm = async (approved) => {
          try {
            const result = await api(`/api/chat/tools/${data.confirmationId}/confirm`, {
              method: 'POST',
              body: JSON.stringify({approved}),
            });
            line.textContent += approved
              ? ` · 已执行：${result.result || ''}`
              : ' · 已取消';
          } catch (error) {
            line.textContent += ` · ${error.message}`;
          }
          confirmButton.remove();
          cancelButton.remove();
        };
        confirmButton.addEventListener('click', () => confirm(true));
        cancelButton.addEventListener('click', () => confirm(false));
        line.appendChild(confirmButton);
        line.appendChild(cancelButton);
      }
      return;
    }
    if (name === 'citations') {
      renderCitations(assistant.citations, data.citations || []);
      return;
    }
    if (name === 'replace') {
      stream.content = data.content || '';
      assistant.bubble.textContent = stream.content;
      return;
    }
    if (name === 'done') {
      state.currentSessionId = data.sessionId || state.currentSessionId;
      finishStream();
      loadSessions();
      return;
    }
    if (name === 'error') {
      assistant.bubble.textContent = stream.content || `生成失败：${data.message || '未知错误'}`;
      assistant.bubble.style.color = '#b23b3b';
      finishStream();
    }
  });

  try {
    const response = await fetch('/api/chat/stream', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Auth-Token': state.token,
      },
      body: JSON.stringify({
        sessionId: state.currentSessionId,
        expertId: state.currentExpertId,
        knowledgeBaseId: $('chat-base-select').value || null,
        content,
      }),
    });
    if (!response.ok) {
      const text = await response.text();
      let message = `请求失败：${response.status}`;
      try { message = JSON.parse(text).error || message; } catch { message = text || message; }
      throw new Error(message);
    }
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    while (true) {
      const {done, value} = await reader.read();
      if (done) break;
      parser(decoder.decode(value, {stream: true}));
    }
  } catch (error) {
    assistant.bubble.textContent = `生成失败：${error.message}`;
    assistant.bubble.style.color = '#b23b3b';
    finishStream();
  }
});

function renderCitations(container, citations) {
  container.innerHTML = '';
  citations.forEach((citation) => {
    const el = document.createElement('div');
    el.className = 'citation';
    const section = citation.sectionPath ? ` > ${citation.sectionPath}` : '';
    el.textContent = `[${citation.id}] ${citation.documentTitle}${section}`;
    const content = document.createElement('pre');
    content.className = 'citation-content hidden';
    content.textContent = citation.content || '';
    el.addEventListener('click', () => content.classList.toggle('hidden'));
    container.appendChild(el);
    container.appendChild(content);
  });
}

function finishStream() {
  state.streaming = false;
  state.stream = null;
  $('send-btn').disabled = false;
  $('chat-input').focus();
}

/* ---------- 知识库 ---------- */

$('upload-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const file = $('upload-file').files[0];
  if (!file) return;
  $('upload-status').textContent = '解析中...';
  const form = new FormData();
  form.append('file', file);
  form.append('title', $('upload-title').value.trim());
  try {
    const baseId = state.currentBaseId;
    if (!baseId) {
      throw new Error('请先选择知识库');
    }
    const result = await api(`/api/knowledge/bases/${baseId}/upload`, {method: 'POST', body: form});
    $('upload-status').textContent = `已上传，文档 ID：${result.documentId}`;
    $('upload-file').value = '';
    $('upload-title').value = '';
    await loadDocuments();
    toast('知识文档已入库');
  } catch (error) {
    $('upload-status').textContent = error.message;
  }
});

async function loadBases() {
  try {
    const bases = await api('/api/knowledge/bases');
    const baseSelect = $('base-select');
    const chatBaseSelect = $('chat-base-select');
    baseSelect.innerHTML = '';
    chatBaseSelect.innerHTML = '<option value="">全部知识库</option>';
    bases.forEach((base) => {
      const option = document.createElement('option');
      option.value = String(base.id);
      option.textContent = `${base.name}（${base.document_count}）`;
      baseSelect.appendChild(option);
      chatBaseSelect.appendChild(option.cloneNode(true));
    });
    const defaultBase = bases.find((base) => base.default_flag) || bases[0];
    if (!state.currentBaseId && defaultBase) {
      state.currentBaseId = String(defaultBase.id);
    }
    if (state.currentBaseId) {
      baseSelect.value = state.currentBaseId;
    }
  } catch {
    // 未登录时由 boot 统一处理。
  }
}

$('base-select').addEventListener('change', async (event) => {
  state.currentBaseId = event.target.value;
  await loadDocuments();
});

$('create-base-btn').addEventListener('click', async () => {
  const name = $('new-base-name').value.trim();
  if (!name) return;
  try {
    await api('/api/knowledge/bases', {
      method: 'POST',
      body: JSON.stringify({name}),
    });
    $('new-base-name').value = '';
    await loadBases();
    toast('知识库已创建');
  } catch (error) {
    toast(error.message);
  }
});

async function loadDocuments() {
  try {
    const baseId = state.currentBaseId;
    const documents = await api(baseId
      ? `/api/knowledge/bases/${baseId}/documents`
      : '/api/knowledge/documents');
    const tbody = $('document-list');
    tbody.innerHTML = '';
    if (!documents.length) {
      tbody.innerHTML = '<tr><td colspan="6" class="muted">还没有文档</td></tr>';
      return;
    }
    documents.forEach((doc) => {
      const tr = document.createElement('tr');
      tr.innerHTML = '<td></td><td></td><td></td><td></td><td></td><td></td>';
      const cells = tr.querySelectorAll('td');
      cells[0].textContent = doc.id;
      cells[1].textContent = doc.title;
      cells[2].textContent = doc.file_name;
      cells[3].textContent = doc.chunk_count;
      cells[4].textContent = formatTime(doc.created_at);
      if (state.role === 'ADMIN') {
        const button = document.createElement('button');
        button.className = 'ghost';
        button.textContent = '删除';
        button.addEventListener('click', async () => {
          if (!confirm('删除文档及其全部片段？')) return;
          await api(`/api/knowledge/documents/${doc.id}`, {method: 'DELETE'});
          await loadDocuments();
        });
        cells[5].appendChild(button);
      }
      tbody.appendChild(tr);
    });
  } catch {
    // 未登录时由 boot 统一处理。
  }
}

$('search-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const query = $('search-input').value.trim();
  const results = $('search-results');
  results.innerHTML = '';
  if (!query) return;
  try {
    const citations = await api('/api/knowledge/search', {
      method: 'POST',
      body: JSON.stringify({query, baseId: state.currentBaseId || null}),
    });
    if (!citations.length) {
      results.innerHTML = '<p class="muted">没有命中，试试更短的关键词或同义词。</p>';
      return;
    }
    citations.forEach((citation) => {
      const el = document.createElement('div');
      el.className = 'search-hit';
      el.innerHTML = '<strong></strong><pre></pre>';
      el.querySelector('strong').textContent =
          `[${citation.id}] ${citation.documentTitle}${citation.sectionPath ? ` > ${citation.sectionPath}` : ''}`;
      el.querySelector('pre').textContent = citation.content;
      results.appendChild(el);
    });
  } catch (error) {
    results.innerHTML = `<p class="error">${escapeHtml(error.message)}</p>`;
  }
});

/* ---------- 启动 ---------- */

boot();
