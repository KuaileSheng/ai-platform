export interface MockCitation {
  id: string;
  title: string;
  sectionPath: string;
  snippet: string;
  content: string;
}

export interface MockToolCall {
  name: string;
  level: 'READ' | 'WRITE' | 'DANGER';
  requiresConfirmation: boolean;
  input: string;
  output: string;
}

export interface MockReply {
  chunks: string[];
  citations: MockCitation[];
  toolCall?: MockToolCall;
}

function delay(ms: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, ms);
  });
}

export function buildMockReply(question: string): MockReply {
  if (question.includes('几点') || question.includes('时间')) {
    return {
      chunks: ['当前时间是 ', '2026-12-03 10:30:00', '。'],
      citations: [],
      toolCall: {
        name: 'current_time',
        level: 'READ',
        requiresConfirmation: false,
        input: '{}',
        output: '2026-12-03 10:30:00',
      },
    };
  }

  if (question.includes('修改') || question.includes('删除')) {
    return {
      chunks: ['该操作会修改业务数据，', '需要你确认后才会执行。'],
      citations: [],
      toolCall: {
        name: 'update_order_status',
        level: 'WRITE',
        requiresConfirmation: true,
        input: '{"orderNo":"SO-2026-001","status":"已完工"}',
        output: '订单 SO-2026-001 状态已更新为 已完工',
      },
    };
  }

  if (question.includes('订单')) {
    return {
      chunks: [
        '杭州一厂当前有 ',
        '2 个待生产订单',
        '：MO-1001、MO-1002。',
      ],
      citations: [],
      toolCall: {
        name: 'demo_orders',
        level: 'READ',
        requiresConfirmation: false,
        input: '{"factory":"杭州一厂"}',
        output: 'MO-1001, MO-1002',
      },
    };
  }

  return {
    chunks: [
      '根据知识库，',
      '新增订单需要先选择款式，再维护 PO 明细，',
      '最后保存并提交审核。',
    ],
    citations: [
      {
        id: 'K1',
        title: '订单操作手册',
        sectionPath: '订单管理 / 新增订单',
        snippet: '新增订单：选择款式 → 维护 PO → 保存 → 提交审核。',
        content:
          '新增订单：进入订单管理，选择款式，维护 PO 明细和颜色尺码数量，保存后提交审核。',
      },
    ],
    toolCall: {
      name: 'search_knowledge',
      level: 'READ',
      requiresConfirmation: false,
      input: '{"query":"新增订单"}',
      output: '命中 1 个切片：订单操作手册#K1',
    },
  };
}

export async function streamMockReply(
  question: string,
  onChunk: (chunk: string) => void,
): Promise<MockReply> {
  const reply = buildMockReply(question);
  for (const chunk of reply.chunks) {
    await delay(120);
    onChunk(chunk);
  }
  return reply;
}
