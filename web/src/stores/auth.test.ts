import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

// sessionStorage shim（node 环境）
class MemStorage {
  private m = new Map<string, string>()
  getItem = (k: string) => this.m.get(k) ?? null
  setItem = (k: string, v: string) => void this.m.set(k, v)
  removeItem = (k: string) => void this.m.delete(k)
  clear = () => this.m.clear()
}
;(globalThis as Record<string, unknown>).sessionStorage = new MemStorage()

vi.mock('../api/http', async () => {
  const actual = await vi.importActual<typeof import('../api/http')>('../api/http')
  return { ...actual, request: vi.fn() }
})

// logout 内部动态 import('../router')，测试里替换为纯 mock，避免依赖浏览器 history
vi.mock('../router', () => ({
  router: { push: vi.fn(), replace: vi.fn() },
}))

import { request } from '../api/http'
import { router } from '../router'
import { useAuthStore, type AuthUser } from './auth'

const mockRequest = vi.mocked(request)

const adminUser: AuthUser = {
  id: 1,
  username: 'admin',
  displayName: '系统管理员',
  role: 'admin',
  mustChangePassword: false,
}

const adminFirstLogin: AuthUser = {
  id: 1,
  username: 'admin',
  displayName: '系统管理员',
  role: 'admin',
  mustChangePassword: true,
}

const normalUser: AuthUser = {
  id: 2,
  username: 'teacher',
  displayName: '张老师',
  role: 'user',
  mustChangePassword: false,
}

describe('useAuthStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    sessionStorage.clear()
    mockRequest.mockReset()
    vi.mocked(router.push).mockClear()
  })

  it('login 解析响应并保存 token / user 到内存与 sessionStorage', async () => {
    mockRequest.mockResolvedValueOnce({ token: 'jwt-token', user: adminUser })

    const store = useAuthStore()
    await store.login('admin', 'secret')

    expect(mockRequest).toHaveBeenCalledWith(
      '/api/auth/login',
      expect.objectContaining({ method: 'POST', body: { username: 'admin', password: 'secret' } }),
    )
    expect(store.token).toBe('jwt-token')
    expect(store.user).toEqual(adminUser)
    expect(store.isLoggedIn).toBe(true)
    expect(sessionStorage.getItem('gjswz-token')).toBe('jwt-token')
    expect(JSON.parse(sessionStorage.getItem('gjswz-user') ?? '')).toMatchObject({
      username: 'admin',
      role: 'admin',
    })
  })

  it('isAdmin / mustChangePassword 依据 user 计算', async () => {
    const store = useAuthStore()
    expect(store.isLoggedIn).toBe(false)
    expect(store.isAdmin).toBe(false)
    expect(store.mustChangePassword).toBe(false)

    mockRequest.mockResolvedValueOnce({ token: 't-user', user: normalUser })
    await store.login('teacher', 'pwd')
    expect(store.isLoggedIn).toBe(true)
    expect(store.isAdmin).toBe(false)
    expect(store.mustChangePassword).toBe(false)

    mockRequest.mockResolvedValueOnce({ token: 't-admin', user: adminFirstLogin })
    await store.login('admin', 'pwd')
    expect(store.isAdmin).toBe(true)
    expect(store.mustChangePassword).toBe(true)
  })

  it('logout 通知后端、清空本地登录态并跳转 /login', async () => {
    mockRequest.mockResolvedValueOnce({ token: 'jwt-token', user: adminUser })
    const store = useAuthStore()
    await store.login('admin', 'secret')

    mockRequest.mockResolvedValueOnce(undefined)
    await store.logout()

    expect(mockRequest).toHaveBeenLastCalledWith('/api/auth/logout', { method: 'POST' })
    expect(store.token).toBe('')
    expect(store.user).toBeNull()
    expect(store.isLoggedIn).toBe(false)
    expect(sessionStorage.getItem('gjswz-token')).toBeNull()
    expect(sessionStorage.getItem('gjswz-user')).toBeNull()
    expect(router.push).toHaveBeenCalledWith('/login')
  })

  it('logout 后端失败时仍清空本地登录态', async () => {
    mockRequest.mockResolvedValueOnce({ token: 'jwt-token', user: adminUser })
    const store = useAuthStore()
    await store.login('admin', 'secret')

    mockRequest.mockRejectedValueOnce(new Error('network down'))
    await store.logout()

    expect(store.isLoggedIn).toBe(false)
    expect(sessionStorage.getItem('gjswz-token')).toBeNull()
    expect(router.push).toHaveBeenCalledWith('/login')
  })

  it('restore 从 sessionStorage 恢复 token 与 user', () => {
    sessionStorage.setItem('gjswz-token', 'saved-token')
    sessionStorage.setItem('gjswz-user', JSON.stringify(adminFirstLogin))

    const store = useAuthStore()
    store.restore()

    expect(store.token).toBe('saved-token')
    expect(store.user?.displayName).toBe('系统管理员')
    expect(store.isLoggedIn).toBe(true)
    expect(store.isAdmin).toBe(true)
    expect(store.mustChangePassword).toBe(true)
  })

  it('restore 无 token 时保持未登录，坏 user JSON 不影响 token', () => {
    const store = useAuthStore()
    store.restore()
    expect(store.isLoggedIn).toBe(false)
    expect(store.user).toBeNull()

    sessionStorage.setItem('gjswz-token', 'only-token')
    sessionStorage.setItem('gjswz-user', '{bad json')
    store.restore()
    expect(store.token).toBe('only-token')
    expect(store.user).toBeNull()
  })

  it('changePassword 更新 token 并清除 mustChangePassword 标记', async () => {
    mockRequest.mockResolvedValueOnce({ token: 'init-token', user: adminFirstLogin })
    const store = useAuthStore()
    await store.login('admin', 'init-pwd')

    mockRequest.mockResolvedValueOnce({
      token: 'fresh-token',
      user: { ...adminFirstLogin, mustChangePassword: false },
    })
    await store.changePassword('init-pwd', 'new-pwd-123')

    expect(mockRequest).toHaveBeenLastCalledWith(
      '/api/auth/change-password',
      expect.objectContaining({
        method: 'POST',
        body: { oldPassword: 'init-pwd', newPassword: 'new-pwd-123' },
      }),
    )
    expect(store.token).toBe('fresh-token')
    expect(store.mustChangePassword).toBe(false)
    expect(sessionStorage.getItem('gjswz-token')).toBe('fresh-token')
  })

  it('fetchMe 用后端数据刷新用户信息', async () => {
    mockRequest.mockResolvedValueOnce({ token: 'jwt-token', user: normalUser })
    const store = useAuthStore()
    await store.login('teacher', 'pwd')

    mockRequest.mockResolvedValueOnce({ ...normalUser, displayName: '张老师（新）' })
    await store.fetchMe()

    expect(store.user?.displayName).toBe('张老师（新）')
    expect(JSON.parse(sessionStorage.getItem('gjswz-user') ?? '')).toMatchObject({
      displayName: '张老师（新）',
    })
  })

  it('markMustChangePassword 置位并持久化（403 自愈）', async () => {
    mockRequest.mockResolvedValueOnce({ token: 'jwt-token', user: adminUser })
    const store = useAuthStore()
    await store.login('admin', 'secret')
    expect(store.mustChangePassword).toBe(false)

    store.markMustChangePassword()

    expect(store.mustChangePassword).toBe(true)
    expect(JSON.parse(sessionStorage.getItem('gjswz-user') ?? '')).toMatchObject({
      mustChangePassword: true,
    })
  })
})
