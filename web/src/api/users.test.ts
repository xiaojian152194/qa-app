import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { HttpError } from './http'
import { createUser, deleteUser, listUsers, resetPassword, updateUser } from './users'

const fetchMock = vi.fn()

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function requestUrl(callIndex = 0): string {
  return String(fetchMock.mock.calls[callIndex]?.[0] ?? '')
}

function requestInit(callIndex = 0): RequestInit {
  return (fetchMock.mock.calls[callIndex]?.[1] ?? {}) as RequestInit
}

function queryOf(callIndex = 0): URLSearchParams {
  const url = requestUrl(callIndex)
  return new URLSearchParams(url.split('?')[1] ?? '')
}

describe('users api', () => {
  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('listUsers 拼装 page/size/keyword 并解包 data', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({
        success: true,
        errorMsg: null,
        data: { total: 1, list: [{ id: 3, username: 'zhang@example.com' }] },
      }),
    )

    const data = await listUsers({ page: 2, size: 20, keyword: ' 张 ' })

    expect(requestUrl()).toBe('/api/users?page=2&size=20&keyword=%E5%BC%A0')
    expect(requestInit().method).toBe('GET')
    expect(data.total).toBe(1)
    expect(data.list[0]?.id).toBe(3)
  })

  it('listUsers 忽略空关键词', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: true, data: { total: 0, list: [] } }))

    await listUsers({ page: 1, size: 10, keyword: '   ' })

    expect(queryOf().has('keyword')).toBe(false)
    expect(queryOf().get('page')).toBe('1')
    expect(queryOf().get('size')).toBe('10')
  })

  it('createUser 以 POST 提交创建参数并返回新用户', async () => {
    const body = {
      username: 'li@example.com',
      displayName: '李四',
      password: 'secret1',
      role: 'user',
    }
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ success: true, data: { id: 9, ...body, status: 1 } }),
    )

    const created = await createUser(body)

    expect(requestUrl()).toBe('/api/users')
    expect(requestInit().method).toBe('POST')
    expect(requestInit().body).toBe(JSON.stringify(body))
    expect(created.id).toBe(9)
  })

  it('updateUser 以 PUT 提交姓名/角色/状态', async () => {
    const body = { displayName: '王五', role: 'admin', status: 0 }
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: true, data: { id: 4, ...body } }))

    const updated = await updateUser(4, body)

    expect(requestUrl()).toBe('/api/users/4')
    expect(requestInit().method).toBe('PUT')
    expect(requestInit().body).toBe(JSON.stringify(body))
    expect(updated.status).toBe(0)
  })

  it('deleteUser 以 DELETE 请求指定用户', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: true, data: null }))

    await deleteUser(7)

    expect(requestUrl()).toBe('/api/users/7')
    expect(requestInit().method).toBe('DELETE')
    expect(requestInit().body).toBeUndefined()
  })

  it('resetPassword 以 POST 提交 newPassword', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: true, data: null }))

    await resetPassword(7, 'new-secret')

    expect(requestUrl()).toBe('/api/users/7/reset-password')
    expect(requestInit().method).toBe('POST')
    expect(requestInit().body).toBe(JSON.stringify({ newPassword: 'new-secret' }))
  })

  it('后端 400 错误时抛出 HttpError 并携带 errorMsg', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ success: false, errorMsg: '用户名已存在' }, 400),
    )

    const error = await createUser({
      username: 'dup@example.com',
      displayName: '重复',
      password: 'secret1',
      role: 'user',
    }).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(HttpError)
    expect((error as HttpError).status).toBe(400)
    expect((error as HttpError).userMessage).toBe('用户名已存在')
  })
})
