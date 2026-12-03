export interface MockTool {
  name: string;
  title: string;
  description: string;
  level: 'READ' | 'WRITE' | 'DANGER';
  requiresConfirmation: boolean;
}

export const mockTools: MockTool[] = [
  {
    name: 'current_time',
    title: '当前时间',
    description: '返回服务器当前时间，只读工具。',
    level: 'READ',
    requiresConfirmation: false,
  },
  {
    name: 'demo_orders',
    title: '演示订单查询',
    description: '按工厂查询演示订单，只读工具。',
    level: 'READ',
    requiresConfirmation: false,
  },
  {
    name: 'search_knowledge',
    title: '知识库检索',
    description: '检索本地知识库并返回引用，只读工具。',
    level: 'READ',
    requiresConfirmation: false,
  },
  {
    name: 'update_order_status',
    title: '修改订单状态',
    description: '写入订单状态，需要人工确认。',
    level: 'WRITE',
    requiresConfirmation: true,
  },
  {
    name: 'delete_order',
    title: '删除订单',
    description: '删除订单，高风险，需要人工确认。',
    level: 'DANGER',
    requiresConfirmation: true,
  },
];

export async function runMockTool(name: string): Promise<string> {
  await new Promise((resolve) => {
    setTimeout(resolve, 300);
  });

  switch (name) {
    case 'current_time': {
      return '2026-12-03 10:30:00';
    }
    case 'demo_orders': {
      return JSON.stringify(
        [
          { code: 'MO-1001', factory: '杭州一厂', status: '待生产' },
          { code: 'MO-1002', factory: '杭州一厂', status: '待生产' },
        ],
        null,
        2,
      );
    }
    case 'search_knowledge': {
      return '命中 1 个切片：订单操作手册#K1';
    }
    case 'update_order_status': {
      return '订单 SO-2026-001 状态已更新为 已完工';
    }
    case 'delete_order': {
      return '订单 SO-2026-001 已删除（模拟）';
    }
    default: {
      return `未知工具: ${name}`;
    }
  }
}
