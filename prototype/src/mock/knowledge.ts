export interface MockKnowledgeBase {
  id: string;
  name: string;
  defaultFlag: boolean;
}

export interface MockKnowledgeDocument {
  id: string;
  baseId: string;
  title: string;
  fileName: string;
  chunkCount: number;
  status: 'READY' | 'PARSING' | 'FAILED';
  updatedAt: string;
}

export const mockKnowledgeBases: MockKnowledgeBase[] = [
  { id: 'base-default', name: '默认知识库', defaultFlag: true },
  { id: 'base-product', name: '产品手册', defaultFlag: false },
];

export const mockDocuments: MockKnowledgeDocument[] = [
  {
    id: 'doc-1',
    baseId: 'base-default',
    title: '订单操作手册',
    fileName: 'order-guide.md',
    chunkCount: 12,
    status: 'READY',
    updatedAt: '2026-12-01',
  },
  {
    id: 'doc-2',
    baseId: 'base-default',
    title: '知识库维护说明',
    fileName: 'knowledge-base.md',
    chunkCount: 8,
    status: 'READY',
    updatedAt: '2026-11-28',
  },
  {
    id: 'doc-3',
    baseId: 'base-product',
    title: '产品规格说明',
    fileName: 'product-spec.md',
    chunkCount: 16,
    status: 'READY',
    updatedAt: '2026-11-26',
  },
  {
    id: 'doc-4',
    baseId: 'base-product',
    title: '历史导入数据',
    fileName: 'legacy.pdf',
    chunkCount: 0,
    status: 'FAILED',
    updatedAt: '2026-11-20',
  },
];

export function createMockKnowledgeBase(name: string): MockKnowledgeBase {
  return {
    id: `base-${Date.now()}`,
    name,
    defaultFlag: false,
  };
}

export function createMockDocument(
  baseId: string,
  fileName: string,
): MockKnowledgeDocument {
  return {
    id: `doc-${Date.now()}`,
    baseId,
    title: fileName.replace(/\.[^.]+$/u, ''),
    fileName,
    chunkCount: 0,
    status: 'PARSING',
    updatedAt: '2026-12-03',
  };
}
