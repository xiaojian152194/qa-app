import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { streamCompletion } from '../api/chat'
import { normalizeCitations } from '../api/citations'
import { ApiError, StallError } from '../api/errors'
import {
  deleteMyConversations,
  listDeletedConversations,
  listMyHistory,
} from '../api/records'
import type { QaRecordItem } from '../api/records'
import { DEFAULT_ADVANCED_CONFIG } from '../config'
import type { DocCitation, SseMessage } from '../api/types'

export type DocCitationFixture = DocCitation // 兼容测试引用

export interface NormalizedStatistics {
  firstTokenRt: number
  tokensPerSec: number
  totalTokens: number
  responseTime: number
}

export interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  stages: string[] // progress 阶段，按出现顺序
  citations: DocCitation[]
  statistics?: NormalizedStatistics
  status: 'streaming' | 'done' | 'error'
  error?: string
  /** 已收到增量 token（type:"text"），用于避免 text_citations 全文重复累加 */
  incremental?: boolean
}

export interface ChatSession {
  id: string
  /** 服务端会话归组 id：同一会话的多轮问答共用；旧本地会话可能缺失 */
  conversationId?: string
  serverSessionId?: string
  title: string
  messages: ChatMessage[]
  createdAt: number
  updatedAt: number
}

const STORAGE_KEY_PREFIX = 'gjswz-qa-sessions'
const MAX_TITLE_LEN = 20

function uuid(): string {
  return crypto.randomUUID?.() ?? `id-${Date.now()}-${Math.random().toString(36).slice(2)}`
}

export const useChatStore = defineStore('chat', () => {
  const sessions = ref<ChatSession[]>([])
  const activeId = ref<string>('')
  const streaming = ref(false)
  const storageKey = ref<string>(`${STORAGE_KEY_PREFIX}:anonymous`)
  let abortController: AbortController | null = null

  const activeSession = computed(() => sessions.value.find(s => s.id === activeId.value))

  /** 会话按用户隔离：key 带用户 id，切换账号后互不可见 */
  function setOwner(userId: number | string | null | undefined) {
    const key = `${STORAGE_KEY_PREFIX}:${userId ?? 'anonymous'}`
    if (key === storageKey.value) return
    storageKey.value = key
    // 切换归属时立即清空并载入该用户自己的会话
    loadFromStorage()
  }

  function persist() {
    localStorage.setItem(storageKey.value, JSON.stringify(sessions.value))
  }

  function loadFromStorage() {
    sessions.value = []
    activeId.value = ''
    try {
      const raw = localStorage.getItem(storageKey.value)
      if (!raw) return
      const list = JSON.parse(raw) as ChatSession[]
      if (Array.isArray(list)) {
        sessions.value = list
        activeId.value = list[0]?.id ?? ''
      }
    } catch {
      // 本地数据损坏则忽略
    }
  }

  function parseRecordTime(value: string | null | undefined, fallback: number): number {
    if (!value) return fallback
    const time = new Date(value.replace(' ', 'T')).getTime()
    return Number.isFinite(time) ? time : fallback
  }

  function parseCitations(raw: string | null | undefined): DocCitation[] {
    if (!raw) return []
    try {
      const parsed = JSON.parse(raw) as unknown
      return normalizeCitations(Array.isArray(parsed) ? parsed : [])
    } catch {
      return []
    }
  }

  /** 把服务端记录按 SFM 会话 id 分组，重建本地会话结构 */
  function remoteRecordsToSessions(records: QaRecordItem[]): ChatSession[] {
    const grouped = new Map<string, QaRecordItem[]>()
    for (const record of records) {
      const key =
        record.conversationId || record.serverSessionId || record.sessionId || `record-${record.id}`
      const list = grouped.get(key)
      if (list) list.push(record)
      else grouped.set(key, [record])
    }

    const result: ChatSession[] = []
    for (const [key, rows] of grouped) {
      rows.sort((a, b) => {
        const diff = parseRecordTime(a.createdAt, 0) - parseRecordTime(b.createdAt, 0)
        return diff !== 0 ? diff : a.id - b.id
      })
      const first = rows[0]
      const last = rows[rows.length - 1]
      let serverSessionId: string | undefined
      for (const row of rows) {
        if (row.serverSessionId) serverSessionId = row.serverSessionId
        else if (!serverSessionId && row.sessionId) serverSessionId = row.sessionId
      }
      const messages: ChatMessage[] = []
      for (const record of rows) {
        messages.push({
          id: `remote-user-${record.id}`,
          role: 'user',
          content: record.question || '',
          stages: [],
          citations: [],
          status: 'done',
        })
        const hasStats =
          record.firstTokenRt != null ||
          record.tokensPerSec != null ||
          record.totalTokens != null ||
          record.costMs != null
        messages.push({
          id: `remote-assistant-${record.id}`,
          role: 'assistant',
          content: record.answer || '',
          stages: [],
          citations: parseCitations(record.citationsJson),
          statistics: hasStats
            ? {
                firstTokenRt: Number(record.firstTokenRt ?? 0),
                tokensPerSec: Number(record.tokensPerSec ?? 0),
                totalTokens: Number(record.totalTokens ?? 0),
                responseTime: Number(record.costMs ?? 0),
              }
            : undefined,
          status: record.status === 'error' ? 'error' : 'done',
          error: record.status === 'error' ? record.errorMsg || '回答失败' : undefined,
        })
      }
      result.push({
        id: key,
        conversationId: key,
        serverSessionId,
        title: (first?.question || '历史对话').slice(0, MAX_TITLE_LEN),
        messages,
        createdAt: parseRecordTime(first?.createdAt, Date.now()),
        updatedAt: parseRecordTime(last?.createdAt, Date.now()),
      })
    }
    return result
  }

  /** 合并服务端历史：本地已有的同一会话不重复导入，手机等新设备可直接看到历史 */
  function mergeRemoteHistory(records: QaRecordItem[], deletedIds: string[] = []) {
    const remoteSessions = remoteRecordsToSessions(records)
    let changed = false
    const deletedSet = new Set(deletedIds)
    if (deletedSet.size) {
      const before = sessions.value.length
      sessions.value = sessions.value.filter(s => {
        const ids = [s.id, s.conversationId, s.serverSessionId].filter(
          (id): id is string => !!id,
        )
        return !ids.some(id => deletedSet.has(id))
      })
      if (sessions.value.length !== before) {
        changed = true
        if (!sessions.value.some(s => s.id === activeId.value)) {
          activeId.value = sessions.value[0]?.id ?? ''
        }
      }
    }
    for (const remote of remoteSessions) {
      const existing = sessions.value.find(
        s =>
          s.id === remote.id ||
          (remote.conversationId && s.conversationId === remote.conversationId) ||
          (remote.serverSessionId && s.serverSessionId === remote.serverSessionId) ||
          (remote.conversationId && s.serverSessionId === remote.conversationId),
      )
      if (existing) {
        // 旧本地会话补齐会话 id，删除时才能精准定位服务端记录
        if (!existing.conversationId && remote.conversationId) {
          existing.conversationId = remote.conversationId
          changed = true
        }
      } else {
        sessions.value.push(remote)
        changed = true
      }
    }
    if (!changed) return
    sessions.value.sort((a, b) => b.updatedAt - a.updatedAt)
    if (!activeId.value || !sessions.value.some(s => s.id === activeId.value)) {
      activeId.value = sessions.value[0]?.id ?? ''
    }
    persist()
  }

  /** 拉取当前用户的服务端问答历史并合并到本地会话 */
  async function syncHistory() {
    try {
      const [records, deletedIds] = await Promise.all([
        listMyHistory(200),
        listDeletedConversations(),
      ])
      mergeRemoteHistory(records, deletedIds)
    } catch {
      // 历史同步失败不影响当前问答功能
    }
  }

  function createSession(): ChatSession {
    const now = Date.now()
    const id = uuid()
    const sess: ChatSession = {
      id,
      conversationId: id,
      title: '新对话',
      messages: [],
      createdAt: now,
      updatedAt: now,
    }
    sessions.value.unshift(sess)
    activeId.value = sess.id
    persist()
    return sessions.value[0] // 经 proxy 读回，避免 raw 引用逃逸响应式
  }

  function ensureSession(): ChatSession {
    return activeSession.value ?? createSession()
  }

  async function deleteSessions(ids: string[]): Promise<number> {
    const idSet = new Set(ids)
    const targets = sessions.value.filter(s => idSet.has(s.id))
    if (!targets.length) return 0
    if (targets.some(s => s.id === activeId.value) && streaming.value) stop()
    const conversationIds = Array.from(
      new Set(targets.map(s => s.conversationId || s.serverSessionId || s.id)),
    )
    const deleted = await deleteMyConversations(conversationIds)
    sessions.value = sessions.value.filter(s => !idSet.has(s.id))
    if (idSet.has(activeId.value)) activeId.value = sessions.value[0]?.id ?? ''
    persist()
    return deleted
  }

  async function deleteSession(id: string) {
    await deleteSessions([id])
  }

  function renameSession(id: string, title: string) {
    const s = sessions.value.find(x => x.id === id)
    if (s && title.trim()) {
      s.title = title.trim().slice(0, MAX_TITLE_LEN)
      persist()
    }
  }

  /** 从消息反查所属会话（流式期间 active 可能已被用户切换/删除） */
  function findSessionOf(m: ChatMessage): ChatSession | undefined {
    return sessions.value.find(s => s.messages.some(x => x.id === m.id))
  }

  function touch(m?: ChatMessage) {
    // 传了 m 但找不到所属会话（流式中被删除）→ 直接 no-op，不误打 active 会话
    const s = m ? findSessionOf(m) : activeSession.value
    if (s) s.updatedAt = Date.now()
  }

  function appendUserMessage(content: string): ChatMessage {
    const sess = ensureSession()
    if (sess.messages.length === 0) sess.title = content.slice(0, MAX_TITLE_LEN)
    const m: ChatMessage = { id: uuid(), role: 'user', content, stages: [], citations: [], status: 'done' }
    sess.messages.push(m)
    touch(m)
    persist()
    return sess.messages[sess.messages.length - 1] // 经 proxy 读回，避免 raw 引用逃逸响应式
  }

  function startAssistantMessage(): ChatMessage {
    const sess = ensureSession()
    const m: ChatMessage = { id: uuid(), role: 'assistant', content: '', stages: [], citations: [], status: 'streaming' }
    sess.messages.push(m)
    streaming.value = true
    touch(m)
    return sess.messages[sess.messages.length - 1] // 经 proxy 读回，避免 raw 引用逃逸响应式
  }

  /** SSE 单条消息 → 更新 assistant 占位消息（按文档 §4.6 时序） */
  function onSseMessage(m: ChatMessage, raw: SseMessage) {
    // 从 m 反查所属会话；会话已被删除时不回退 activeSession，避免 sessionId 串台
    const sess = findSessionOf(m)
    if (sess && raw.id && !sess.serverSessionId) sess.serverSessionId = raw.id
    const msg = raw.message
    if (!msg) return
    const f = msg.features ?? {}
    switch (msg.type) {
      case 'progress':
        if (typeof f.progress === 'string' && f.progress) m.stages.push(f.progress)
        break
      case 'text':
        // 实际接口的增量 token 块（未列于文档 §4.10）：message.content 逐块追加
        if (msg.content) {
          m.content += msg.content
          m.incremental = true
        }
        break
      case 'text_citations':
        // 全文块；若已走 text 增量则跳过，避免重复累加
        if (!m.incremental) {
          for (const t of f.text_citations ?? []) m.content += t.text ?? ''
        }
        break
      case 'doc_citations':
        // 真实接口是 [{query, documents:[...]}] 包装结构，需归一化为扁平文档列表
        m.citations = normalizeCitations(f.doc_citations)
        break
      case 'statistics':
        m.statistics = {
          firstTokenRt: Number(f.first_token_rt ?? 0),
          tokensPerSec: Number(f.tokens_per_sec ?? 0),
          totalTokens: Number(f.total_tokens ?? 0),
          responseTime: Number(f.response_time ?? 0),
        }
        break
      case 'search_citations':
        // 辅助召回仅作展示预留，第一版不渲染
        break
      default:
        if (raw.status_code === 'ERROR') {
          m.status = 'error'
          m.error = '服务返回错误，请重试'
        }
    }
  }

  function finishAssistantMessage(m: ChatMessage) {
    if (m.status === 'streaming') m.status = 'done'
    streaming.value = false
    abortController = null
    touch(m)
    persist()
  }

  function failAssistantMessage(m: ChatMessage, e: unknown) {
    m.status = 'error'
    if (e instanceof ApiError || e instanceof StallError) m.error = e.userMessage
    else if ((e as Error)?.name === 'AbortError') {
      m.error = ''
      m.status = m.content ? 'done' : 'error'
      if (!m.content) m.error = '已停止生成'
    } else m.error = '网络异常，请检查连接后重试'
    streaming.value = false
    abortController = null
    touch(m)
    persist()
  }

  /** 发送一条提问并消费流式回答 */
  async function send(content: string) {
    const text = content.trim()
    if (!text || streaming.value) return
    appendUserMessage(text)
    const m = startAssistantMessage()
    abortController = new AbortController()
    try {
      await streamCompletion(
        {
          content: text,
          sessionId: activeSession.value?.serverSessionId,
          conversationId: activeSession.value?.conversationId || activeSession.value?.id,
          advancedConfig: DEFAULT_ADVANCED_CONFIG,
          signal: abortController.signal,
        },
        { onMessage: raw => onSseMessage(m, raw) },
      )
      finishAssistantMessage(m)
    } catch (e) {
      failAssistantMessage(m, e)
    }
  }

  /** 原位重试上一条失败的回答（复用上一条 user 问题，不重复追加提问） */
  async function retry() {
    if (streaming.value) return
    const sess = activeSession.value
    if (!sess) return
    const last = sess.messages[sess.messages.length - 1]
    if (!last || last.role !== 'assistant' || last.status !== 'error') return
    const lastUser = [...sess.messages].reverse().find(x => x.role === 'user')
    if (!lastUser) return

    // 复用上一条 assistant 占位，原地重新流式
    last.content = ''
    last.stages = []
    last.citations = []
    last.statistics = undefined
    last.error = undefined
    last.incremental = undefined
    last.status = 'streaming'
    streaming.value = true
    abortController = new AbortController()
    try {
      await streamCompletion(
        {
          content: lastUser.content,
          sessionId: sess.serverSessionId,
          conversationId: sess.conversationId || sess.id,
          advancedConfig: DEFAULT_ADVANCED_CONFIG,
          signal: abortController.signal,
        },
        { onMessage: raw => onSseMessage(last, raw) },
      )
      finishAssistantMessage(last)
    } catch (e) {
      failAssistantMessage(last, e)
    }
  }

  /** 停止生成（中止当前流） */
  function stop() {
    abortController?.abort()
  }

  return {
    sessions,
    activeId,
    activeSession,
    streaming,
    setOwner,
    createSession,
    deleteSession,
    deleteSessions,
    renameSession,
    appendUserMessage,
    startAssistantMessage,
    onSseMessage,
    finishAssistantMessage,
    loadFromStorage,
    mergeRemoteHistory,
    syncHistory,
    send,
    retry,
    stop,
  }
})
