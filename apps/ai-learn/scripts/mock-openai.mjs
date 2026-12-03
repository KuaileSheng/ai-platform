/**
 * 本地 Mock OpenAI 服务，用于没有 API Key 时学习完整链路。
 *
 * 用法：
 *   node scripts/mock-openai.mjs
 * 然后在页面「设置」里填：
 *   Base URL: http://localhost:9002
 *   模型标识: mock
 *   API Key: test
 *
 * 它会根据问题返回不同的工具调用，随后把工具结果作为回答返回，
 * 用来验证「流式输出 + 工具循环 + 知识引用」是否正常。
 */
import http from 'node:http';

const PORT = 9002;

function chunk(delta, finishReason = null) {
  return {
    id: 'chatcmpl-mock',
    object: 'chat.completion.chunk',
    created: Math.floor(Date.now() / 1000),
    model: 'mock',
    choices: [{index: 0, delta, finish_reason: finishReason}],
  };
}

function send(res, payload) {
  res.write(`data: ${JSON.stringify(payload)}\n\n`);
}

function textResponse(res, text) {
  send(res, chunk({role: 'assistant', content: ''}));
  for (const piece of text.match(/.{1,12}/gu) || [text]) {
    send(res, chunk({content: piece}));
  }
  send(res, chunk({}, 'stop'));
  res.write('data: [DONE]\n\n');
  res.end();
}

function toolResponse(res, name, args) {
  send(res, chunk({
    role: 'assistant',
    tool_calls: [{
      index: 0,
      id: `call_${Date.now()}`,
      type: 'function',
      function: {name, arguments: JSON.stringify(args)},
    }],
  }));
  send(res, chunk({}, 'tool_calls'));
  res.write('data: [DONE]\n\n');
  res.end();
}

function lastUser(messages) {
  return [...messages].reverse().find((message) => message.role === 'user')?.content || '';
}

function lastTool(messages) {
  return [...messages].reverse().find((message) => message.role === 'tool')?.content || '';
}

const server = http.createServer(async (req, res) => {
  if (req.method !== 'POST' || !req.url.endsWith('/chat/completions')) {
    res.writeHead(404).end('not found');
    return;
  }
  let raw = '';
  for await (const part of req) {
    raw += part;
  }
  const body = JSON.parse(raw || '{}');
  const messages = body.messages || [];
  const toolContent = lastTool(messages);
  const question = lastUser(messages);

  // 页面的“测试连接”走非流式 call，返回普通 JSON completion。
  if (!body.stream) {
    res.writeHead(200, {'Content-Type': 'application/json; charset=utf-8'});
    res.end(JSON.stringify({
      id: 'chatcmpl-mock',
      object: 'chat.completion',
      created: Math.floor(Date.now() / 1000),
      model: 'mock',
      choices: [{
        index: 0,
        message: {role: 'assistant', content: 'OK'},
        finish_reason: 'stop',
      }],
      usage: {prompt_tokens: 1, completion_tokens: 1, total_tokens: 2},
    }));
    return;
  }

  res.writeHead(200, {
    'Content-Type': 'text/event-stream; charset=utf-8',
    'Cache-Control': 'no-cache',
    Connection: 'keep-alive',
  });

  if (toolContent) {
    // 工具结果里如果有 K 编号，回答时带出来，验证引用回填。
    const cite = toolContent.match(/"id":"(K\d+)"/)?.[1];
    const summary = toolContent.length > 500 ? `${toolContent.slice(0, 500)}...` : toolContent;
    textResponse(res, `工具调用成功。${cite ? `参考 [${cite}]。` : ''}\n${summary}`);
    return;
  }

  if (/修改|状态/iu.test(question)) {
    toolResponse(res, 'update_order_status', {
      orderNo: 'SO-2026-001',
      status: '已完工',
    });
    return;
  }
  if (/几点|时间|time/iu.test(question)) {
    toolResponse(res, 'current_time', {});
    return;
  }
  if (/新增|操作|知识|手册|怎么/iu.test(question)) {
    toolResponse(res, 'search_knowledge', {query: '新增订单'});
    return;
  }
  if (/订单|order/iu.test(question)) {
    toolResponse(res, 'demo_orders', {keyword: '杭州'});
    return;
  }
  textResponse(res, `这是 Mock 模型的回答。你问的是：${question || '（空）'}`);
});

server.listen(PORT, () => {
  console.log(`Mock OpenAI listening on http://localhost:${PORT}`);
});
