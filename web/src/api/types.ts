/** ── 分页结构（后端 PageResult：total + 当前页 list） ── */
export interface PageData<T> {
  total: number
  list: T[]
}

/** ── 接口二：RAG 问答请求体 ── */
export interface ChatRequestMessage {
  role: 'user'
  content: string
}

export interface EmbeddingConfig {
  enable: boolean
  top_k: number
  threshold: number
  doc_ids: string[]
}

export interface DocEsConfig {
  enable: boolean
  top_k: number
  doc_ids: string[]
}

export interface KnowledgeEsConfig {
  top_k: number
  threshold: number
}

export interface RankConfig {
  enable: boolean
  top_k: number
  threshold: number
}

export interface AdvancedConfig {
  embedding_config: EmbeddingConfig
  doc_es_config: DocEsConfig
  knowledge_es_config: KnowledgeEsConfig
  rank_config: RankConfig
}

export interface ChatRequestBody {
  messages: ChatRequestMessage[]
  stream: boolean
  advanced_config?: AdvancedConfig
}

/** ── SSE 单条消息外层 ── */
export interface SseMessage {
  id: string // 会话 sessionId
  app_id: string
  action_id: string
  index: number
  created_time: number
  status_code: 'SUCCESS' | 'ERROR' | string
  version: string
  model: string
  prompt_tokens: number
  completion_tokens: number
  total_tokens: number
  finish: boolean
  debug_info_map?: Record<string, unknown>
  message?: {
    role: 'assistant'
    type: SseMessageType
    action_id: string
    features: SseFeatures
    content: string
  }
}

export type SseMessageType =
  | 'progress'
  | 'search_citations'
  | 'doc_citations'
  | 'text_citations'
  | 'text'
  | 'statistics'
  | 'error'
  | string

export interface SearchCitation {
  documents: unknown[]
  query: string
}

export interface TextCitation {
  query: string
  text: string
}

export interface ChunkPosition {
  page: number
  textContent: string
  textType: 'line' | 'paragraph' | string
  textBbox: [number, number, number, number] // [x, y, width, height] 0~1 相对坐标
}

/** 文档定位信息（真实接口返回在 metadata.doc_ref 中） */
export interface DocRef {
  id?: string
  title?: string
  pageIndex?: number
  content?: string
  llm_content?: string
  documentUrl?: string
  chunk_position?: ChunkPosition | ChunkPosition[]
  [key: string]: unknown
}

export interface CitationMetadata {
  id?: string
  out_record_id?: string
  file_code?: string
  file_title?: string
  title?: string
  /** 真实接口常见字段：文档名（如 63947-00），常与 file_title 相同 */
  name?: string
  pageIndex?: number
  page_content?: string
  llm_content?: string
  content?: string
  documentUrl?: string
  vec_score?: number
  es_score?: number
  normalized_score?: number
  rerank_score?: number
  /** 真实接口返回的是 ES 原始分（可能 >100），不保证 0~100 */
  score?: number
  chunk_position?: ChunkPosition | ChunkPosition[]
  /** 定位信息容器 */
  doc_ref?: DocRef
  [key: string]: unknown
}

export interface DocCitation {
  metadata: CitationMetadata
  page_content: string
  type: 'Document' | string
}

/**
 * 真实接口的 doc_citations 元素是包装对象：`{ query, documents: DocCitation[] }`。
 * 早期文档描述为直接的 DocCitation 数组，这里两者都兼容。
 */
export interface DocCitationBundle {
  query?: string
  documents?: DocCitation[]
}

export interface Statistics {
  first_token_rt: number // ms
  tokens_per_sec: number
  total_tokens: number
  response_time: number // ms
}

export interface SseFeatures {
  progress?: string
  search_citations?: SearchCitation[]
  doc_citations?: Array<DocCitation | DocCitationBundle>
  text_citations?: TextCitation[]
  first_token_rt?: number
  tokens_per_sec?: number
  total_tokens?: number
  response_time?: number
  [key: string]: unknown
}
