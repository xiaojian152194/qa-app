import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('../api/records', () => ({
  listMyHistory: vi.fn().mockResolvedValue([]),
  listDeletedConversations: vi.fn().mockResolvedValue([]),
  deleteMyConversation: vi.fn().mockResolvedValue(1),
  deleteMyConversations: vi.fn().mockResolvedValue(2),
}))

// localStorage shim（node 环境）
class MemStorage {
  private m = new Map<string, string>()
  getItem = (k: string) => this.m.get(k) ?? null
  setItem = (k: string, v: string) => void this.m.set(k, v)
  removeItem = (k: string) => void this.m.delete(k)
  clear = () => this.m.clear()
}
;(globalThis as Record<string, unknown>).localStorage = new MemStorage()
;(globalThis as Record<string, unknown>).sessionStorage = new MemStorage()

import { useChatStore, type DocCitationFixture } from './chat'
import type { QaRecordItem } from '../api/records'
import { deleteMyConversations } from '../api/records'

const citation: DocCitationFixture = {
  metadata: { file_title: '香料植物.pdf', pageIndex: 3, score: 86 },
  page_content: '内容片段',
  type: 'Document',
}

describe('useChatStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    sessionStorage?.clear?.()
    vi.clearAllMocks()
  })

  it('新建会话成为当前会话，标题默认新对话', () => {
    const s = useChatStore()
    const sess = s.createSession()
    expect(s.activeSession?.id).toBe(sess.id)
    expect(sess.title).toBe('新对话')
    expect(sess.messages).toEqual([])
  })

  it('首条用户消息把会话标题改为前 20 字', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('这是一条超过二十个字符的用户提问内容用于测试标题截断逻辑')
    expect(s.activeSession?.title.length).toBe(20)
    expect(s.activeSession?.title).toContain('这是一条')
  })

  it('startAssistantMessage 返回占位消息，streaming 状态为 true', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('问题')
    const m = s.startAssistantMessage()
    expect(m.status).toBe('streaming')
    expect(s.streaming).toBe(true)
    const msgs = s.activeSession?.messages ?? []
    expect(msgs[msgs.length - 1]?.role).toBe('assistant')
  })

  it('onSseMessage 处理 progress / text_citations / doc_citations / statistics / sessionId', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('问题')
    const m = s.startAssistantMessage()

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 1,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'progress', action_id: '', features: { progress: '检索知识词...' }, content: '' },
    } as never)
    expect(m.stages).toEqual(['检索知识词...'])
    expect(s.activeSession?.serverSessionId).toBe('sess-abc')

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 2,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'text_citations', action_id: '', features: { text_citations: [{ query: '', text: '香料' }] }, content: '' },
    } as never)
    expect(m.content).toBe('香料')

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 3,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'doc_citations', action_id: '', features: { doc_citations: [citation] }, content: '' },
    } as never)
    expect(m.citations).toHaveLength(1)

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 4,
      finish: true,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'statistics', action_id: '', features: { first_token_rt: 500, tokens_per_sec: 20, total_tokens: 100, response_time: 3000 }, content: '' },
    } as never)
    expect(m.statistics?.firstTokenRt).toBe(500)
  })

  it('text 增量 token 累加，text_citations 全文不重复累加', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('问题')
    const m = s.startAssistantMessage()

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 1,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'text', action_id: '', features: {}, content: '香料' },
    } as never)
    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 2,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'text', action_id: '', features: {}, content: '植物' },
    } as never)
    expect(m.content).toBe('香料植物')

    // 后续 text_citations 是全文，不应重复累加
    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 3,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'text_citations', action_id: '', features: { text_citations: [{ query: '', text: '香料植物' }] }, content: '' },
    } as never)
    expect(m.content).toBe('香料植物')
  })

  it('finishAssistantMessage 落库到 localStorage', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('问题')
    const m = s.startAssistantMessage()
    m.content = '回答'
    s.finishAssistantMessage(m)
    expect(m.status).toBe('done')
    expect(s.streaming).toBe(false)
    const raw = localStorage.getItem('gjswz-qa-sessions:anonymous')
    expect(raw).toBeTruthy()
    expect(raw).toContain('问题')
    expect(raw).toContain('回答')
  })

  it('loadFromStorage 恢复会话', () => {
    localStorage.setItem(
      'gjswz-qa-sessions:anonymous',
      JSON.stringify([{ id: 'x1', title: '旧会话', messages: [], createdAt: 1, updatedAt: 1 }]),
    )
    const s = useChatStore()
    s.loadFromStorage()
    expect(s.sessions).toHaveLength(1)
    expect(s.sessions[0].title).toBe('旧会话')
  })

  it('会话按用户隔离：切换 owner 后读不到别人的历史', () => {
    const s = useChatStore()
    s.setOwner(1)
    s.loadFromStorage()
    s.createSession()
    s.appendUserMessage('用户1的问题')

    s.setOwner(2)
    s.loadFromStorage()
    expect(s.sessions).toEqual([])
    s.createSession()
    s.appendUserMessage('用户2的问题')

    s.setOwner(1)
    s.loadFromStorage()
    expect(s.sessions).toHaveLength(1)
    expect(s.sessions[0].messages[0]?.content).toBe('用户1的问题')

    s.setOwner(2)
    s.loadFromStorage()
    expect(s.sessions).toHaveLength(1)
    expect(s.sessions[0].messages[0]?.content).toBe('用户2的问题')
  })

  it('deleteSession 移除会话并切换 active', async () => {
    const s = useChatStore()
    const a = s.createSession()
    const b = s.createSession()
    expect(s.activeSession?.id).toBe(b.id)
    await s.deleteSession(b.id)
    expect(vi.mocked(deleteMyConversations)).toHaveBeenCalledWith([b.conversationId || b.id])
    expect(s.sessions.map(x => x.id)).toEqual([a.id])
    expect(s.activeSession?.id).toBe(a.id)
  })

  it('deleteSessions 批量删除并保留未选中的会话', async () => {
    const s = useChatStore()
    const a = s.createSession()
    const b = s.createSession()
    const c = s.createSession()
    await s.deleteSessions([b.id, c.id])
    const calledIds = [...(vi.mocked(deleteMyConversations).mock.calls[0]?.[0] ?? [])].sort()
    expect(calledIds).toEqual([b.conversationId || b.id, c.conversationId || c.id].sort())
    expect(s.sessions.map(x => x.id)).toEqual([a.id])
    expect(s.activeSession?.id).toBe(a.id)
  })

  it('合并服务端历史：按会话分组、解析引用并避免重复导入', () => {
    const s = useChatStore()
    s.setOwner(1)
    s.loadFromStorage()
    const citationsJson = JSON.stringify([{ query: '问题一', documents: [citation] }])
    const records: QaRecordItem[] = [
      {
        id: 1,
        userId: 1,
        username: 'admin@inspur.com',
        conversationId: 'C1',
        sessionId: 'S1',
        serverSessionId: 'S1',
        question: '问题一',
        answer: '回答一',
        citationsJson,
        model: 'qwen',
        promptTokens: 1,
        completionTokens: 2,
        totalTokens: 3,
        firstTokenRt: 100,
        tokensPerSec: 5,
        costMs: 1000,
        status: 'success',
        errorMsg: null,
        createdAt: '2026-12-09 10:00:00',
        finishedAt: '2026-12-09 10:00:01',
        deleted: false,
        deletedBy: null,
        deletedByUsername: null,
        deletedAt: null,
      },
      {
        id: 2,
        userId: 1,
        username: 'admin@inspur.com',
        conversationId: 'C1',
        sessionId: 'S1',
        serverSessionId: 'S1-next',
        question: '问题二',
        answer: '回答二',
        citationsJson: null,
        model: 'qwen',
        promptTokens: 1,
        completionTokens: 2,
        totalTokens: 3,
        firstTokenRt: 120,
        tokensPerSec: 5,
        costMs: 1000,
        status: 'success',
        errorMsg: null,
        createdAt: '2026-12-09 10:01:00',
        finishedAt: '2026-12-09 10:01:01',
        deleted: false,
        deletedBy: null,
        deletedByUsername: null,
        deletedAt: null,
      },
      {
        id: 3,
        userId: 1,
        username: 'admin@inspur.com',
        conversationId: 'C2',
        sessionId: null,
        serverSessionId: 'S2',
        question: '另一个会话',
        answer: '回答三',
        citationsJson: null,
        model: 'qwen',
        promptTokens: 1,
        completionTokens: 2,
        totalTokens: 3,
        firstTokenRt: 80,
        tokensPerSec: 5,
        costMs: 900,
        status: 'error',
        errorMsg: '超时',
        createdAt: '2026-12-09 09:00:00',
        finishedAt: null,
        deleted: false,
        deletedBy: null,
        deletedByUsername: null,
        deletedAt: null,
      },
    ]

    s.mergeRemoteHistory(records)
    expect(s.sessions).toHaveLength(2)
    // 同一 conversationId 的两轮问答即使 serverSessionId 变化也应归为同一会话
    const session1 = s.sessions.find(x => x.conversationId === 'C1')
    expect(session1?.title).toBe('问题一')
    expect(session1?.messages).toHaveLength(4)
    expect(session1?.messages[1]?.citations).toHaveLength(1)
    expect(session1?.messages[1]?.statistics?.firstTokenRt).toBe(100)
    const session2 = s.sessions.find(x => x.conversationId === 'C2')
    expect(session2?.messages[1]?.status).toBe('error')

    // 重复同步不会重复导入
    s.mergeRemoteHistory(records)
    expect(s.sessions).toHaveLength(2)
    expect(s.activeSession).toBeTruthy()
  })

  it('服务端已软删除的会话会从本地缓存中清理', () => {
    const s = useChatStore()
    s.setOwner(1)
    s.loadFromStorage()
    const a = s.createSession()
    const b = s.createSession()
    // 旧本地会话可能只保存了 serverSessionId，也要能匹配删除 id
    b.conversationId = undefined
    b.serverSessionId = 'legacy-session-id'

    s.mergeRemoteHistory([], [a.conversationId || a.id, 'legacy-session-id'])
    expect(s.sessions).toEqual([])
    // 再次合并也不会把已删除会话带回（服务端 history 本身不会返回已删除记录）
    s.mergeRemoteHistory([], [a.conversationId || a.id, 'legacy-session-id'])
    expect(s.sessions).toEqual([])
  })
})
