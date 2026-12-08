import { request } from './http'
import { buildQuery } from './query'
import type { PageData } from './types'

/** 用户管理接口的对外视图（与后端 UserView 一致，不含密码） */
export interface UserItem {
  id: number
  username: string
  displayName: string
  role: string
  /** 1 启用 / 0 禁用 */
  status: number
  mustChangePassword: boolean
  createdAt: string
  /** 从未登录时为 null */
  lastLoginAt: string | null
}

export interface ListUsersParams {
  page: number
  size: number
  /** 模糊匹配账号 / 姓名 */
  keyword?: string
}

export interface UserCreateBody {
  username: string
  displayName: string
  password: string
  role: string
}

export interface UserUpdateBody {
  displayName: string
  role: string
  /** 1 启用 / 0 禁用 */
  status: number
}

/** 分页查询用户（仅 admin） */
export function listUsers(params: ListUsersParams): Promise<PageData<UserItem>> {
  const query = buildQuery({
    page: params.page,
    size: params.size,
    keyword: params.keyword,
  })
  return request<PageData<UserItem>>(`/api/users?${query}`)
}

/** 新建用户，返回创建后的用户 */
export function createUser(body: UserCreateBody): Promise<UserItem> {
  return request<UserItem>('/api/users', { method: 'POST', body })
}

/** 修改用户姓名 / 角色 / 状态 */
export function updateUser(id: number, body: UserUpdateBody): Promise<UserItem> {
  return request<UserItem>(`/api/users/${id}`, { method: 'PUT', body })
}

/** 删除用户 */
export function deleteUser(id: number): Promise<void> {
  return request<void>(`/api/users/${id}`, { method: 'DELETE' })
}

/** 重置指定用户密码（重置后该用户下次登录需修改密码） */
export function resetPassword(id: number, newPassword: string): Promise<void> {
  return request<void>(`/api/users/${id}/reset-password`, {
    method: 'POST',
    body: { newPassword },
  })
}
