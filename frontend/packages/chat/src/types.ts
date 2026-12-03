export interface AiCitation {
  id: string;
  documentTitle: string;
  sectionPath?: string;
  content?: string;
}

export interface AiWebCitation {
  id: string;
  title: string;
  url: string;
  snippet?: string;
  publishedAt?: string;
  site?: string;
}

export interface AiToolEvent {
  callId: number;
  toolCode: string;
  toolName: string;
  level: string;
  status: string;
  message?: string;
  confirmationId?: string;
}

export interface AiChatMessage {
  role: 'user' | 'assistant';
  content: string;
  citations?: AiCitation[];
  webCitations?: AiWebCitation[];
  tools?: AiToolEvent[];
}
