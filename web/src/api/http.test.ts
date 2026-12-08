import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

// sessionStorage shim（node 环境）
class MemStorage {
  private m = new Map<string, string>()
  getItem = (k: string) => this.m.get(k) ?? null
  setItem = (k: string, v: string) => void this.m.set(k, v)
  removeItem = (k: string) => void this.m.delete(k)
  clear = () => this.m.clear()
}
;(globalThis as Record<string, unknown>).sessionStorage = new MemStorage()

import { HttpError, clearToken, getToken, request, setToken } from './http'

const fetchMock = vi.fn()

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function headersOf(callIndex = 0): Record<string, string> {
  const init = fetchMock.mock.calls[callIndex]?.[1] as RequestInit | undefined
  return (init?.headers ?? {}) as Record<string, string>
}

describe('http request', () => {
  beforeEach(() => {
    sessionStorage.clear()
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('自动附加 Bearer token 并解包 data 信封', async () => {
    setToken('abc-token')
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: true, errorMsg: null, data: { ok: 1 } }))

    const data = await request<{ ok: number }>('/api/demo')

    expect(data).toEqual({ ok: 1 })
    expect(fetchMock).toHaveBeenCalledWith('/api/demo', expect.objectContaining({ method: 'GET' }))
    expect(headersOf().Authorization).toBe('Bearer abc-token')
  })

  it('auth=false 时不带 token，body 序列化为 JSON', async () => {
    setToken('stale-token')
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: true, data: { token: 'new' } }))

    await request('/api/auth/login', {
      method: 'POST',
      body: { username: 'admin', password: 'pwd' },
      auth: false,
    })

    expect(headersOf().Authorization).toBeUndefined()
    expect(headersOf()['Content-Type']).toBe('application/json')
    const init = fetchMock.mock.calls[0]?.[1] as RequestInit
    expect(init.body).toBe(JSON.stringify({ username: 'admin', password: 'pwd' }))
  })

  it('非 2xx 抛出 HttpError 并携带后端 errorMsg', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: false, errorMsg: '用户名或密码错误' }, 400))

    const error = await request('/api/auth/login', { method: 'POST', body: {}, auth: false }).catch(
      (e: unknown) => e,
    )

    expect(error).toBeInstanceOf(HttpError)
    expect((error as HttpError).status).toBe(400)
    expect((error as HttpError).userMessage).toBe('用户名或密码错误')
  })

  it('错误响应没有 body 时使用默认文案', async () => {
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 500 }))

    const error = await request('/api/demo').catch((e: unknown) => e)

    expect((error as HttpError).userMessage).toBe('请求失败（HTTP 500）')
  })

  it('401 清空本地 token 并抛出错误', async () => {
    setToken('expired-token')
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: false, errorMsg: '未登录或登录已过期' }, 401))

    const error = await request('/api/auth/me').catch((e: unknown) => e)

    expect((error as HttpError).status).toBe(401)
    expect((error as HttpError).userMessage).toBe('未登录或登录已过期')
    expect(getToken()).toBeNull()
  })

  it('登录接口 401 只清 token，不抛默认登录过期文案', async () => {
    setToken('old-token')
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: false, errorMsg: '用户名或密码错误' }, 401))

    const error = await request('/api/auth/login', { method: 'POST', body: {}, auth: false }).catch(
      (e: unknown) => e,
    )

    expect((error as HttpError).userMessage).toBe('用户名或密码错误')
    expect(getToken()).toBeNull()
  })

  it('200 但 success=false 同样抛错', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: false, errorMsg: '业务失败' }))

    const error = await request('/api/demo').catch((e: unknown) => e)

    expect((error as HttpError).userMessage).toBe('业务失败')
  })

  it('403 强制改密提示直接作为 userMessage 抛出', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ success: false, errorMsg: '请先修改初始密码' }, 403),
    )

    const error = await request('/api/users').catch((e: unknown) => e)

    expect((error as HttpError).status).toBe(403)
    expect((error as HttpError).userMessage).toBe('请先修改初始密码')
  })

  it('getToken / setToken / clearToken 读写 sessionStorage', () => {
    clearToken()
    expect(getToken()).toBeNull()
    setToken('t-1')
    expect(getToken()).toBe('t-1')
    clearToken()
    expect(getToken()).toBeNull()
  })
})
