const TOKEN_KEY = 'ai-query-token';
const PROGRESS_KEY = 'ai-query-learning-progress-v1';
const RING_CIRCUMFERENCE = 314;

const state = {
  path: null,
  progress: loadProgress(),
  user: null,
};

const $ = (id) => document.getElementById(id);

function loadProgress() {
  try {
    return JSON.parse(localStorage.getItem(PROGRESS_KEY) || '{}');
  } catch {
    return {};
  }
}

function saveProgress() {
  localStorage.setItem(PROGRESS_KEY, JSON.stringify(state.progress));
}

function escapeHtml(value) {
  return String(value == null ? '' : value)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function pretty(value) {
  return JSON.stringify(value, null, 2);
}

function toast(message) {
  const node = $('toast');
  node.textContent = message;
  node.classList.remove('hidden');
  setTimeout(() => node.classList.add('hidden'), 2400);
}

function token() {
  return localStorage.getItem(TOKEN_KEY) || '';
}

async function api(path, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (token()) {
    headers['X-Auth-Token'] = token();
  }
  if (options.body && !(options.body instanceof FormData)) {
    headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(options.body);
  }
  const response = await fetch(path, { ...options, headers });
  if (response.status === 401) {
    localStorage.removeItem(TOKEN_KEY);
    showLogin();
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
    const message = (data && (data.message || data.error)) || `请求失败：${response.status}`;
    const error = new Error(message);
    error.status = response.status;
    error.data = data;
    throw error;
  }
  return data;
}

async function streamQuery(question, onEvent) {
  const response = await fetch('/api/query/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token() ? { 'X-Auth-Token': token() } : {}),
    },
    body: JSON.stringify({ datasourceCode: 'demo', question }),
  });
  if (response.status === 401) {
    localStorage.removeItem(TOKEN_KEY);
    showLogin();
    throw new Error('登录已过期，请重新登录');
  }
  if (!response.ok || !response.body) {
    throw new Error(`请求失败：${response.status}`);
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true }).replace(/\r\n/gu, '\n');
    const blocks = buffer.split('\n\n');
    buffer = blocks.pop() || '';
    for (const block of blocks) {
      let name = '';
      let data = '';
      for (const line of block.split('\n')) {
        if (line.startsWith('event:')) name = line.slice(6).trim();
        else if (line.startsWith('data:')) data += line.slice(5).trim();
      }
      if (name) {
        let payload = {};
        try {
          payload = data ? JSON.parse(data) : {};
        } catch {
          payload = { raw: data };
        }
        onEvent(name, payload);
      }
    }
  }
}

function showLogin() {
  $('login-view').classList.remove('hidden');
  $('app-view').classList.add('hidden');
}

function showApp() {
  $('login-view').classList.add('hidden');
  $('app-view').classList.remove('hidden');
}

$('login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  $('login-error').textContent = '';
  try {
    const result = await api('/api/auth/login', {
      method: 'POST',
      body: {
        username: $('login-username').value.trim(),
        password: $('login-password').value,
      },
    });
    localStorage.setItem(TOKEN_KEY, result.token);
    state.user = result.username;
    await boot();
  } catch (exception) {
    $('login-error').textContent = exception.message;
  }
});

$('logout-btn').addEventListener('click', async () => {
  try {
    await api('/api/auth/logout', { method: 'POST' });
  } catch {
    // 本地退出即可
  }
  localStorage.removeItem(TOKEN_KEY);
  showLogin();
});

$('reset-progress').addEventListener('click', () => {
  state.progress = {};
  saveProgress();
  renderAll();
  toast('学习进度已重置');
});

async function boot() {
  if (!token()) {
    showLogin();
    return;
  }
  try {
    const me = await api('/api/auth/me');
    state.user = me.username;
    $('current-user').textContent = `${me.username} / ${me.role}`;
    showApp();
    await loadPath();
    await loadRuntime();
  } catch (exception) {
    showLogin();
  }
}

async function loadPath() {
  const response = await fetch('/learning-path.json');
  if (!response.ok) {
    throw new Error('学习路径加载失败');
  }
  state.path = await response.json();
  $('path-title').textContent = state.path.title;
  $('path-subtitle').textContent = state.path.subtitle;
  renderAll();
}

async function loadRuntime() {
  const box = $('runtime-stats');
  try {
    const overview = await api('/api/learning/overview');
    const catalog = overview.catalog || {};
    const lastEval = overview.lastEval;
    box.innerHTML = [
      `<div class="stat-line"><span>实现里程碑</span><b>${overview.milestones.length}</b></div>`,
      `<div class="stat-line"><span>表 / 列</span><b>${catalog.tables} / ${catalog.columns}</b></div>`,
      `<div class="stat-line"><span>指标 / 维度</span><b>${catalog.metrics} / ${catalog.dimensions}</b></div>`,
      `<div class="stat-line"><span>业务今天</span><b>${escapeHtml(overview.referenceDate)}</b></div>`,
      `<div class="stat-line"><span>最近评测</span><b>${lastEval ? `${lastEval.passed}/${lastEval.total}` : '暂无'}</b></div>`,
    ].join('');
  } catch (exception) {
    box.innerHTML = `<div class="muted">运行时快照加载失败：${escapeHtml(exception.message)}</div>`;
  }
}

function allChapters() {
  return (state.path?.phases || []).flatMap((phase) => phase.chapters || []);
}

function chapterDone(chapterId) {
  return Boolean(state.progress[chapterId]);
}

function markDone(chapterId) {
  state.progress[chapterId] = true;
  saveProgress();
  refreshProgress();
  renderPhaseNav();
}

function refreshProgress() {
  const chapters = allChapters();
  const done = chapters.filter((item) => chapterDone(item.id)).length;
  const percent = chapters.length ? Math.round((done / chapters.length) * 100) : 0;
  $('progress-percent').textContent = `${percent}%`;
  $('progress-count').textContent = `${done} / ${chapters.length} 章节`;
  $('ring-value').style.strokeDashoffset = String(
    RING_CIRCUMFERENCE - (RING_CIRCUMFERENCE * percent) / 100,
  );
}

function renderAll() {
  if (!state.path) return;
  refreshProgress();
  renderRuntimeless();
  renderPhaseNav();
  renderRoadmap();
  renderChapters();
}

function renderRuntimeless() {
  // 章节列表变化时只刷新进度环与导航。
}

function renderPhaseNav() {
  const nav = $('phase-nav');
  nav.innerHTML = '';
  for (const phase of state.path.phases) {
    const block = document.createElement('section');
    block.className = 'phase-block';
    const head = document.createElement('div');
    head.className = 'phase-head';
    head.textContent = phase.title;
    block.appendChild(head);
    for (const chapter of phase.chapters) {
      const button = document.createElement('button');
      button.className = `chapter-link${chapterDone(chapter.id) ? ' done' : ''}`;
      button.innerHTML = `<span class="dot"></span><span>${chapter.order}. ${escapeHtml(chapter.title)}</span>`;
      button.addEventListener('click', () => {
        document.getElementById(`chapter-${chapter.id}`)?.scrollIntoView({ behavior: 'smooth' });
      });
      block.appendChild(button);
    }
    nav.appendChild(block);
  }
}

function renderRoadmap() {
  const roadmap = $('roadmap');
  roadmap.innerHTML = '';
  for (const phase of state.path.phases) {
    const card = document.createElement('div');
    card.className = 'roadmap-card';
    card.innerHTML = `<b>${escapeHtml(phase.title)}</b><span>${phase.chapters.length} 章</span>`;
    card.addEventListener('click', () => {
      const first = phase.chapters[0];
      document.getElementById(`chapter-${first.id}`)?.scrollIntoView({ behavior: 'smooth' });
    });
    roadmap.appendChild(card);
  }
}

function renderChapters() {
  const container = $('chapters');
  container.innerHTML = '';
  for (const chapter of allChapters()) {
    const card = document.createElement('article');
    card.className = 'chapter-card';
    card.id = `chapter-${chapter.id}`;
    card.innerHTML = `
      <div class="chapter-head">
        <div>
          <p class="eyebrow">CHAPTER ${chapter.order}</p>
          <h2>${escapeHtml(chapter.title)}</h2>
          <p class="chapter-summary">${escapeHtml(chapter.summary)}</p>
        </div>
        <div>
          <span class="badge">${escapeHtml(chapter.duration)}</span>
          <span class="badge level">${escapeHtml(chapter.level)}</span>
        </div>
      </div>
      <div class="section-title">学完你应该能</div>
      <ul class="goal-list">${chapter.goals.map((goal) => `<li>${escapeHtml(goal)}</li>`).join('')}</ul>
      <div class="section-title">关键概念</div>
      <div class="concept-grid">${chapter.concepts.map((item) => `
        <div class="concept"><b>${escapeHtml(item.term)}</b><span>${escapeHtml(item.desc)}</span></div>
      `).join('')}</div>
      <div class="section-title">相关代码</div>
      <div class="code-list">${chapter.code.map((item) => `
        <div class="code-item"><code>${escapeHtml(item.path)}</code><span class="muted">${escapeHtml(item.note)}</span></div>
      `).join('')}</div>
    `;
    card.appendChild(renderExercise(chapter));
    card.appendChild(renderQuiz(chapter));
    container.appendChild(card);
  }
}

function exerciseShell(chapter) {
  const exercise = chapter.exercise;
  const box = document.createElement('section');
  box.className = 'exercise';
  box.innerHTML = `
    <h3>练习：${escapeHtml(exercise.title || '')}</h3>
    <p class="exercise-desc">${escapeHtml(exercise.desc || '')}</p>
  `;
  return box;
}

function resultBox(parent) {
  const result = document.createElement('pre');
  result.className = 'result-box';
  parent.appendChild(result);
  return result;
}

function actionRow(parent) {
  const row = document.createElement('div');
  row.className = 'exercise-actions';
  parent.appendChild(row);
  return row;
}

function makeButton(label, onClick, className = 'primary') {
  const button = document.createElement('button');
  button.className = className;
  button.type = 'button';
  button.textContent = label;
  button.addEventListener('click', onClick);
  return button;
}

function renderExercise(chapter) {
  const exercise = chapter.exercise || { type: 'read', title: '阅读', desc: '' };
  const box = exerciseShell(chapter);
  const result = resultBox(box);
  result.textContent = '等待运行…';

  if (exercise.type === 'guard') {
    const row = document.createElement('div');
    row.className = 'exercise-row';
    const textarea = document.createElement('textarea');
    textarea.value = exercise.sql || '';
    row.appendChild(textarea);
    box.insertBefore(row, result);
    const actions = actionRow(box);
    actions.appendChild(makeButton('检查 SQL', async () => {
      result.className = 'result-box';
      result.textContent = '检查中…';
      try {
        const data = await api('/api/learning/guard-check', {
          method: 'POST',
          body: { datasourceCode: 'demo', sql: textarea.value },
        });
        result.className = `result-box ${data.allowed ? 'ok' : 'bad'}`;
        result.textContent = pretty(data);
      } catch (exception) {
        result.className = 'result-box bad';
        result.textContent = exception.message;
      }
    }));
  } else if (exercise.type === 'ask' || exercise.type === 'link' || exercise.type === 'prompt') {
    const row = document.createElement('div');
    row.className = 'exercise-row';
    const input = document.createElement('input');
    input.value = exercise.question || '';
    row.appendChild(input);
    box.insertBefore(row, result);
    const actions = actionRow(box);
    actions.appendChild(makeButton('运行', async () => {
      result.className = 'result-box';
      result.textContent = '运行中…';
      try {
        let data;
        if (exercise.type === 'ask') {
          data = await api('/api/query/ask', {
            method: 'POST',
            body: { datasourceCode: 'demo', question: input.value.trim() },
          });
          if (data.status === 'SUCCESS') markDone(chapter.id);
        } else if (exercise.type === 'link') {
          data = await api('/api/learning/link-summary', {
            method: 'POST',
            body: { datasourceCode: 'demo', question: input.value.trim() },
          });
        } else {
          data = await api('/api/learning/prompt-preview', {
            method: 'POST',
            body: { datasourceCode: 'demo', question: input.value.trim() },
          });
        }
        result.className = 'result-box ok';
        result.textContent = pretty(data);
      } catch (exception) {
        result.className = 'result-box bad';
        result.textContent = exception.message;
      }
    }));
  } else if (exercise.type === 'stream') {
    const row = document.createElement('div');
    row.className = 'exercise-row';
    const input = document.createElement('input');
    input.value = exercise.question || '';
    row.appendChild(input);
    box.insertBefore(row, result);
    const actions = actionRow(box);
    actions.appendChild(makeButton('观察事件流', async () => {
      result.className = 'result-box';
      result.textContent = '';
      const lines = [];
      try {
        await streamQuery(input.value.trim(), (name, data) => {
          lines.push(`${name}: ${JSON.stringify(data).slice(0, 240)}`);
          result.textContent = lines.join('\n');
        });
        result.className = 'result-box ok';
        markDone(chapter.id);
      } catch (exception) {
        result.className = 'result-box bad';
        result.textContent = exception.message;
      }
    }));
  } else if (exercise.type === 'multiturn') {
    const row = document.createElement('div');
    row.className = 'exercise-row';
    const first = document.createElement('input');
    first.value = exercise.firstQuestion || '';
    const second = document.createElement('input');
    second.value = exercise.secondQuestion || '';
    row.append(first, second);
    box.insertBefore(row, result);
    const actions = actionRow(box);
    actions.appendChild(makeButton('两轮运行', async () => {
      result.className = 'result-box';
      result.textContent = '第一轮…';
      try {
        const one = await api('/api/query/ask', {
          method: 'POST',
          body: { datasourceCode: 'demo', question: first.value.trim() },
        });
        result.textContent += `\n${pretty({ status: one.status, sessionId: one.sessionId, rows: one.rowCount })}\n\n第二轮…`;
        const two = await api('/api/query/ask', {
          method: 'POST',
          body: {
            sessionId: one.sessionId,
            datasourceCode: 'demo',
            question: second.value.trim(),
          },
        });
        result.textContent += `\n${pretty({ status: two.status, sessionId: two.sessionId, attempts: two.attempts, sql: two.sql, rows: two.rows })}`;
        result.className = 'result-box ok';
        markDone(chapter.id);
      } catch (exception) {
        result.className = 'result-box bad';
        result.textContent = exception.message;
      }
    }));
  } else if (exercise.type === 'eval') {
    const actions = actionRow(box);
    actions.appendChild(makeButton('运行评测', async () => {
      result.className = 'result-box';
      result.textContent = '评测运行中，真实模型大约需要 1 分钟…';
      try {
        const data = await api('/api/query/eval/run', { method: 'POST', body: {} });
        result.className = 'result-box ok';
        result.textContent = pretty(data);
        markDone(chapter.id);
      } catch (exception) {
        result.className = 'result-box bad';
        result.textContent = exception.message;
      }
    }));
  } else {
    result.remove();
  }
  return box;
}

function renderQuiz(chapter) {
  const quiz = chapter.quiz;
  const box = document.createElement('section');
  box.className = 'quiz';
  box.innerHTML = `<h3>自测：${escapeHtml(quiz.question)}</h3>`;
  const explain = document.createElement('p');
  explain.className = 'quiz-explain';
  explain.textContent = '选择一个答案。';
  quiz.options.forEach((option, index) => {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'quiz-option';
    button.textContent = option;
    button.addEventListener('click', () => {
      box.querySelectorAll('.quiz-option').forEach((node) => {
        node.classList.remove('correct', 'wrong');
      });
      if (index === quiz.answer) {
        button.classList.add('correct');
        explain.textContent = `正确。${quiz.explain}`;
        markDone(chapter.id);
      } else {
        button.classList.add('wrong');
        explain.textContent = '再试一次，或者回到上面的概念和代码。';
      }
    });
    box.appendChild(button);
  });
  box.appendChild(explain);
  return box;
}

boot();
