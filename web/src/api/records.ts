import { request } from './http'
import { buildQuery } from './query'
import type { PageData } from './types'

/** 问答记录列表项（列表接口不返回 citationsJson） */
export interface QaRecordItem {
  id: number
  userId: number
  username: string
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
  })
  return request<PageData<QaRecordItem>>(`/api/qa-records?${query}`)
}

/** 删除问答记录（仅 admin） */
export function deleteQaRecord(id: number): Promise<void> {
  return request<void>(`/api/qa-records/${id}`, { method: 'DELETE' })
}

/** 批量删除问答记录（仅 admin），返回实际删除条数 */
export function batchDeleteQaRecords(ids: number[]): Promise<number> {
  return request<number>('/api/qa-records/batch-delete', { method: 'POST', body: { ids } })
}

/** 删除全部问答记录（仅 admin），返回实际删除条数 */
export function deleteAllQaRecords(): Promise<number> {
  return request<number>('/api/qa-records', { method: 'DELETE' })
}

/** 当前登录用户自己的问答历史（跨设备同步用） */
export function listMyHistory(limit = 200): Promise<QaRecordItem[]> {
  return request<QaRecordItem[]>(`/api/chat/history?limit=${limit}`)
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
