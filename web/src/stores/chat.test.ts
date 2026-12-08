import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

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

  it('deleteSession 移除会话并切换 active', () => {
    const s = useChatStore()
    const a = s.createSession()
    const b = s.createSession()
    expect(s.activeSession?.id).toBe(b.id)
    s.deleteSession(b.id)
    expect(s.sessions.map(x => x.id)).toEqual([a.id])
    expect(s.activeSession?.id).toBe(a.id)
  })
})
