/**
 * 统一 HTTP 封装：JWT 附加、统一错误结构（{success,errorMsg,data}）解包、401 失效处理。
 *
 * 后端所有接口成功时返回 `{success:true, data}`，失败时返回非 2xx +
 * `{success:false, errorMsg}`，这里统一解包为业务数据并在失败时抛出 {@link HttpError}。
 */

const TOKEN_KEY = 'gjswz-token'

/** 接口错误：status 为 HTTP 状态码（0 表示网络层失败），userMessage 为可直接展示的中文提示 */
export class HttpError extends Error {
  readonly status: number
  readonly userMessage: string

  constructor(status: number, userMessage: string) {
    super(`HTTP ${status}: ${userMessage}`)
    this.name = 'HttpError'
    this.status = status
    this.userMessage = userMessage
  }
}

function readLocal(key: string): string | null {
  try {
    return localStorage.getItem(key)
  } catch {
    return null
  }
}

function writeLocal(key: string, value: string | null): void {
  try {
    if (value === null) localStorage.removeItem(key)
    else localStorage.setItem(key, value)
  } catch {
    // 隐私模式 / 存储已满时忽略，登录态仅存内存
  }
}

export function getToken(): string | null {
  return readLocal(TOKEN_KEY)
}

export function setToken(token: string): void {
  writeLocal(TOKEN_KEY, token)
}

export function clearToken(): void {
  writeLocal(TOKEN_KEY, null)
}

function isOnLoginPage(): boolean {
  return typeof window !== 'undefined' && window.location.pathname === '/login'
}

/**
 * 401 统一处理：清 token 并回到登录页。
 * 已在登录页时不重复跳转，避免刷新循环（也保证登录失败能展示后端 errorMsg）。
 */
export function handleUnauthorized(): void {
  clearToken()
  if (typeof window === 'undefined' || isOnLoginPage()) return
  window.location.href = '/login'
}

export interface RequestOptions {
  method?: string
  /** 对象会序列化为 JSON；字符串原样发送 */
  body?: unknown
  headers?: Record<string, string>
  /** 是否附加 Authorization，默认 true；登录接口应传 false */
  auth?: boolean
}

function hasHeader(headers: Record<string, string>, name: string): boolean {
  const lower = name.toLowerCase()
  return Object.keys(headers).some(key => key.toLowerCase() === lower)
}

function parseJson(text: string): unknown {
  if (!text) return null
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}

function extractErrorMsg(body: unknown): string {
  if (body && typeof body === 'object') {
    const record = body as Record<string, unknown>
    if (typeof record.errorMsg === 'string' && record.errorMsg) return record.errorMsg
    if (typeof record.message === 'string' && record.message) return record.message
  }
  return ''
}

export async function request<T>(path: string, opts: RequestOptions = {}): Promise<T> {
  const withAuth = opts.auth !== false
  const headers: Record<string, string> = { Accept: 'application/json', ...(opts.headers ?? {}) }

  let payload: string | undefined
  if (opts.body !== undefined && opts.body !== null) {
    if (typeof opts.body === 'string') {
      payload = opts.body
    } else {
      payload = JSON.stringify(opts.body)
      if (!hasHeader(headers, 'Content-Type')) headers['Content-Type'] = 'application/json'
    }
  }

  if (withAuth) {
    const token = getToken()
    if (token) headers.Authorization = `Bearer ${token}`
  }

  let resp: Response
  try {
    resp = await fetch(path, {
      method: opts.method ?? 'GET',
      headers,
      body: payload,
    })
  } catch {
    throw new HttpError(0, '网络异常，请检查连接后重试')
  }

  const text = await resp.text().catch(() => '')
  const parsed = parseJson(text)
  const message = extractErrorMsg(parsed)

  if (resp.status === 401) {
    // 登录接口本身 401 时只清旧 token，不跳转，否则会把错误提示刷掉
    if (withAuth) handleUnauthorized()
    else clearToken()
    throw new HttpError(401, message || '登录已过期，请重新登录')
  }

  if (!resp.ok) {
    throw new HttpError(resp.status, message || `请求失败（HTTP ${resp.status}）`)
  }

  // 标准信封：{success, errorMsg, data}
  if (parsed && typeof parsed === 'object' && 'success' in parsed) {
    const envelope = parsed as { success: boolean; errorMsg?: string | null; data?: T }
    if (!envelope.success) {
      throw new HttpError(resp.status, envelope.errorMsg || `请求失败（HTTP ${resp.status}）`)
    }
    return envelope.data as T
  }

  if (parsed !== null) return parsed as T
  return text as unknown as T
}
