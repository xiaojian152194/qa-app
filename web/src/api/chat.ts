import { ApiError, StallError } from './errors'
import { getToken, handleForcePasswordRequired, handleUnauthorized } from './http'
import { createSseParser } from './sseParser'
import type { AdvancedConfig, SseMessage } from './types'

export interface StreamOptions {
  content: string
  /** 多轮上下文透传（首次不送） */
  sessionId?: string
  /** 前端会话 id（用于历史记录归组与删除） */
  conversationId?: string
  advancedConfig?: AdvancedConfig
  /** 外部中止（停止按钮） */
  signal?: AbortSignal
}

export interface StreamHandlers {
  onMessage: (msg: SseMessage) => void
}

const STALL_TIMEOUT_MS = 30_000
const MAX_429_RETRIES = 1

/** 从后端错误响应里提取可直接展示的 errorMsg */
function extractErrorMessage(body: unknown): string {
  if (body && typeof body === 'object') {
    const record = body as Record<string, unknown>
    if (typeof record.errorMsg === 'string') return record.errorMsg
    if (typeof record.message === 'string') return record.message
  }
  return ''
}

async function readStream(resp: Response, onMessage: (m: SseMessage) => void, stall: { poke: () => void }) {
  if (!resp.body) throw new ApiError(resp.status, 'INTERNAL_ERROR', 'empty body')
  const reader = resp.body.getReader()
  const decoder = new TextDecoder()
  const parser = createSseParser()
  const seen = new Set<number>()
  let finished = false

  const handle = (raw: unknown) => {
    const msg = raw as SseMessage
    if (typeof msg.index === 'number') {
      if (seen.has(msg.index)) return // 断线重连可能重复，按 index 去重
      seen.add(msg.index)
    }
    if (msg.finish) finished = true
    onMessage(msg)
  }

  try {
    for (;;) {
      stall.poke()
      const { done, value } = await reader.read()
      if (done) break
      stall.poke()
      const events = [...parser.feed(decoder.decode(value, { stream: true }))]
      events.forEach(handle)
      if (finished) break
    }
    parser.flush().forEach(handle)
  } finally {
    // finish 提前 break 或异常退出时主动关闭底层连接（文档：收到 finish=true 客户端主动关闭流）
    await reader.cancel().catch(() => {})
    reader.releaseLock()
  }
}

async function requestOnce(opts: StreamOptions, headers: Record<string, string>): Promise<Response> {
  const token = getToken()
  return fetch('/api/chat/completions', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(opts.sessionId ? { 'x-session-id': opts.sessionId } : {}),
      ...(opts.conversationId ? { 'x-conversation-id': opts.conversationId } : {}),
      ...headers,
    },
    body: JSON.stringify({
      messages: [{ role: 'user', content: opts.content }],
      stream: true,
      ...(opts.advancedConfig ? { advanced_config: opts.advancedConfig } : {}),
    }),
    signal: opts.signal ?? null,
  })
}

export async function streamCompletion(opts: StreamOptions, handlers: StreamHandlers): Promise<void> {
  const controller = new AbortController()

  // 30s 僵死看门狗：每次收到数据重置
  let watchdog: ReturnType<typeof setTimeout> | undefined
  const stall = {
    poke: () => {
      clearTimeout(watchdog)
      watchdog = setTimeout(() => controller.abort(), STALL_TIMEOUT_MS)
    },
  }
  stall.poke()

  const effectiveSignal = opts.signal
    ? mergeSignals(opts.signal, controller.signal)
    : controller.signal

  try {
    for (let attempt = 0; ; attempt++) {
      const resp = await requestOnce({ ...opts, signal: effectiveSignal }, {})
      if (resp.status === 429 && attempt < MAX_429_RETRIES) {
        const raw = Number(resp.headers.get('Retry-After') ?? resp.headers.get('X-RateLimit-Retry-After'))
        // 头缺失/非法/非正数时按默认 30s，封顶 120s
        const retryAfter = Number.isFinite(raw) && raw > 0 ? raw : 30
        // 退避期间摘下看门狗，避免等待中被误判僵死
        clearTimeout(watchdog)
        await sleep(Math.min(retryAfter, 120) * 1000, effectiveSignal)
        stall.poke() // 新请求发出前重新上膛
        continue
      }
      if (!resp.ok) {
        // 登录态失效：清 token 回登录页（handleUnauthorized 内部避免重复跳转）
        if (resp.status === 401) handleUnauthorized()
        const body = await resp.json().catch(() => null)
        const errorMsg = extractErrorMessage(body)
        // 403 强制改密：本地自愈并跳改密页
        if (resp.status === 403 && errorMsg.includes('修改初始密码')) {
          await handleForcePasswordRequired()
        }
        throw new ApiError(resp.status, errorMsg, errorMsg || undefined, errorMsg || undefined)
      }
      await readStream(resp, handlers.onMessage, stall)
      return
    }
  } catch (e) {
    if ((e as Error).name === 'AbortError') {
      if (controller.signal.aborted && !(opts.signal?.aborted)) throw new StallError()
      throw e // 用户主动停止
    }
    throw e
  } finally {
    clearTimeout(watchdog)
  }
}

function sleep(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    const t = setTimeout(() => {
      signal?.removeEventListener('abort', onAbort)
      resolve()
    }, ms)
    const onAbort = () => {
      clearTimeout(t)
      reject(new DOMException('aborted', 'AbortError'))
    }
    signal?.addEventListener('abort', onAbort, { once: true })
  })
}

/** 合并两个 AbortSignal（用户停止 + 僵死看门狗） */
function mergeSignals(a: AbortSignal, b: AbortSignal): AbortSignal {
  const c = new AbortController()
  const fire = () => c.abort()
  if (a.aborted || b.aborted) {
    c.abort()
    return c.signal
  }
  a.addEventListener('abort', fire, { once: true })
  b.addEventListener('abort', fire, { once: true })
  return c.signal
}
