import { request } from './http'
import { buildQuery } from './query'
import type { PageData } from './types'

/** 问答记录列表项（列表接口不返回 citationsJson） */
export interface QaRecordItem {
  id: number
  userId: number
  username: string
  /** 前端会话 id：同一会话的多轮问答共用 */
  conversationId: string | null
  sessionId: string | null
  serverSessionId?: string | null
  question: string
  answer: string
  /** 引用原文 JSON 字符串，仅详情接口返回 */
  citationsJson?: string | null
  model: string | null
  promptTokens: number | null
  completionTokens: number | null
  totalTokens: number | null
  firstTokenRt: number | null
  tokensPerSec: number | null
  costMs: number | null
  /** success / error / stopped */
  status: string
  errorMsg?: string | null
  /** yyyy-MM-dd HH:mm:ss */
  createdAt: string
  finishedAt: string | null
  /** 软删除状态与审计信息 */
  deleted: boolean
  deletedBy: number | null
  deletedByUsername: string | null
  deletedAt: string | null
}

/** 单条引用（citationsJson 解析后的元素，兼容 doc_citations 结构） */
export interface QaCitationMeta {
  file_title?: string
  title?: string
  pageIndex?: number
  score?: number
  rerank_score?: number
  vec_score?: number
  [key: string]: unknown
}

export interface QaCitation {
  metadata?: QaCitationMeta
  page_content?: string
  type?: string
  [key: string]: unknown
}

export interface ListQaRecordsParams {
  page: number
  size: number
  /** 用户账号或姓名（模糊匹配） */
  user?: string
  /** 模糊匹配问题 / 答案 */
  keyword?: string
  /** yyyy-MM-dd HH:mm:ss */
  from?: string
  /** yyyy-MM-dd HH:mm:ss */
  to?: string
  /** 是否已删除：true 已删除 / false 正常 / 省略全部 */
  deleted?: boolean
}

export interface ListLoginRecordsParams {
  page: number
  size: number
  /** 用户账号或姓名（模糊匹配） */
  user?: string
  success?: boolean
  /** yyyy-MM-dd HH:mm:ss */
  from?: string
  /** yyyy-MM-dd HH:mm:ss */
  to?: string
}

export interface LoginRecordItem {
  id: number
  /** 登录名不存在时为 null */
  userId: number | null
  username: string
  success: boolean
  ip: string | null
  userAgent: string | null
  message: string | null
  /** yyyy-MM-dd HH:mm:ss */
  loginAt: string
}

/** 分页查询问答记录（仅 admin） */
export function listQaRecords(params: ListQaRecordsParams): Promise<PageData<QaRecordItem>> {
  const query = buildQuery({
    page: params.page,
    size: params.size,
    user: params.user,
    keyword: params.keyword,
    from: params.from,
    to: params.to,
    deleted: params.deleted,
  })
  return request<PageData<QaRecordItem>>(`/api/qa-records?${query}`)
}

/** 当前登录用户自己的问答历史（跨设备同步用） */
export function listMyHistory(limit = 200): Promise<QaRecordItem[]> {
  return request<QaRecordItem[]>(`/api/chat/history?limit=${limit}`)
}

/** 当前用户已删除的会话 id（用于跨设备清理本地历史缓存） */
export function listDeletedConversations(): Promise<string[]> {
  return request<string[]>('/api/chat/history/deleted')
}

/** 删除当前用户自己的一个历史会话（软删除，返回删除记录数） */
export function deleteMyConversation(conversationId: string): Promise<number> {
  return request<number>(`/api/chat/history/${encodeURIComponent(conversationId)}`, { method: 'DELETE' })
}

/** 批量删除当前用户自己的历史会话（软删除，返回删除记录数） */
export function deleteMyConversations(conversationIds: string[]): Promise<number> {
  return request<number>('/api/chat/history/batch-delete', {
    method: 'POST',
    body: { conversationIds },
  })
}

/** 问答记录详情（含 citationsJson） */
export function getQaRecord(id: number): Promise<QaRecordItem> {
  return request<QaRecordItem>(`/api/qa-records/${id}`)
}

/** 分页查询登录记录（仅 admin） */
export function listLoginRecords(params: ListLoginRecordsParams): Promise<PageData<LoginRecordItem>> {
  const query = buildQuery({
    page: params.page,
    size: params.size,
    user: params.user,
    success: params.success,
    from: params.from,
    to: params.to,
  })
  return request<PageData<LoginRecordItem>>(`/api/login-records?${query}`)
}
