export interface MockKnowledgeDocument {
  id: string;
  title: string;
  fileName: string;
  chunkCount: number;
  status: 'READY' | 'PARSING' | 'FAILED';
  updatedAt: string;
}

export const mockDocuments: MockKnowledgeDocument[] = [
  {
    id: 'doc-1',
    title: '订单操作手册',
    fileName: 'order-guide.md',
    chunkCount: 12,
    status: 'READY',
    updatedAt: '2026-12-01',
  },
  {
    id: 'doc-2',
    title: '知识库维护说明',
    fileName: 'knowledge-base.md',
    chunkCount: 8,
    status: 'READY',
    updatedAt: '2026-11-28',
  },
  {
    id: 'doc-3',
    title: '历史导入数据',
    fileName: 'legacy.pdf',
    chunkCount: 0,
    status: 'FAILED',
    updatedAt: '2026-11-20',
  },
];

export function createMockDocument(fileName: string): MockKnowledgeDocument {
  return {
    id: `doc-${Date.now()}`,
    title: fileName.replace(/\.[^.]+$/u, ''),
    fileName,
    chunkCount: 0,
    status: 'PARSING',
    updatedAt: '2026-12-03',
  };
}
