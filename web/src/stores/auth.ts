import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { clearToken, getToken, request, setToken } from '../api/http'

/** 与后端 LoginResponse.UserView 保持一致 */
export interface AuthUser {
  id: number
  username: string
  displayName: string
  role: string
  mustChangePassword: boolean
}

export interface AuthSession {
  token: string
  user: AuthUser
}

const USER_KEY = 'gjswz-user'

function readStoredUser(): AuthUser | null {
  try {
    // 与 token 一同使用 sessionStorage：关闭浏览器后不再保留登录态
    const raw = sessionStorage.getItem(USER_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as unknown
    if (parsed && typeof parsed === 'object' && typeof (parsed as AuthUser).username === 'string') {
      return parsed as AuthUser
    }
    return null
  } catch {
    return null
  }
}

function writeStoredUser(user: AuthUser | null): void {
  try {
    if (user) sessionStorage.setItem(USER_KEY, JSON.stringify(user))
    else sessionStorage.removeItem(USER_KEY)
  } catch {
    // 忽略存储异常，登录态在内存中仍然有效
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref('')
  const user = ref<AuthUser | null>(null)

  const isLoggedIn = computed(() => token.value.length > 0)
  const isAdmin = computed(() => user.value?.role === 'admin')
  const mustChangePassword = computed(() => user.value?.mustChangePassword === true)

  function saveSession(session: AuthSession): void {
    token.value = session.token
    user.value = session.user
    setToken(session.token)
    writeStoredUser(session.user)
  }

  function clearSession(): void {
    token.value = ''
    user.value = null
    clearToken()
    writeStoredUser(null)
  }

  /** 登录：token 与用户信息同时落内存和 sessionStorage */
  async function login(username: string, password: string): Promise<void> {
    const session = await request<AuthSession>('/api/auth/login', {
      method: 'POST',
      body: { username, password },
      // 登录不需要（也不应带上）旧 token；失败的 401 不能触发页面跳转
      auth: false,
    })
    saveSession(session)
  }

  /** 退出：先尽力通知后端（失败忽略），再清本地登录态并回登录页 */
  async function logout(): Promise<void> {
    try {
      await request<void>('/api/auth/logout', { method: 'POST' })
    } catch {
      // 后端不可用也不阻塞退出
    }
    clearSession()
    // 动态导入避免 router -> store -> router 的循环依赖
    const { router } = await import('../router')
    await router.push('/login')
  }

  /** 用后端最新数据刷新当前用户（角色 / 强制改密状态以服务端为准） */
  async function fetchMe(): Promise<AuthUser> {
    const me = await request<AuthUser>('/api/auth/me')
    user.value = me
    writeStoredUser(me)
    return me
  }

  /** 修改密码：后端返回新 token 与 user（mustChangePassword=false） */
  async function changePassword(oldPassword: string, newPassword: string): Promise<void> {
    const session = await request<AuthSession>('/api/auth/change-password', {
      method: 'POST',
      body: { oldPassword, newPassword },
    })
    saveSession(session)
  }

  /** 应用启动时从 sessionStorage 恢复登录态 */
  function restore(): void {
    const saved = getToken()
    if (!saved) {
      token.value = ''
      user.value = null
      return
    }
    token.value = saved
    user.value = readStoredUser()
  }

  /**
   * 后端 403「请先修改初始密码」时本地自愈：把当前用户标记为待改密并持久化，
   * 让路由守卫立即生效（user 丢失时先从 sessionStorage 兜底恢复）。
   */
  function markMustChangePassword(): void {
    if (!token.value) {
      const saved = getToken()
      if (saved) token.value = saved
    }
    if (!user.value) user.value = readStoredUser()
    if (!user.value) return
    user.value = { ...user.value, mustChangePassword: true }
    writeStoredUser(user.value)
  }

  return {
    token,
    user,
    isLoggedIn,
    isAdmin,
    mustChangePassword,
    login,
    logout,
    fetchMe,
    changePassword,
    restore,
    markMustChangePassword,
  }
})
