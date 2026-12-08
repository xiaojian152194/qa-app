import { ApiError } from './errors'
import { getToken, handleForcePasswordRequired, handleUnauthorized } from './http'
import type { ApiEnvelope, KbListData } from './types'

/** 从响应体里尽力提取业务错误码/网关提示信息 */
function pickBizCode(body: unknown): string {
  if (body && typeof body === 'object') {
    const b = body as Record<string, unknown>
    if (typeof b.errorCode === 'string' && b.errorCode) return b.errorCode
    if (typeof b.code === 'string' && b.code) return b.code
    if (typeof b.message === 'string' && b.message) return b.message
    if (typeof b.errorMsg === 'string' && b.errorMsg) return b.errorMsg
  }
  return ''
}

export async function fetchKbList(pageIndex: number, pageSize: number): Promise<KbListData> {
  const token = getToken()
  const resp = await fetch('/api/kb/list', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ pageIndex, pageSize }),
  })
  const body = (await resp.json().catch(() => null)) as ApiEnvelope<KbListData> | null
  // 后端统一错误结构里的 errorMsg 优先作为展示文案，config 映射仅兜底
  const errorMsg = typeof body?.errorMsg === 'string' ? body.errorMsg : ''
  if (resp.status === 401) {
    // 登录态失效：清 token 回登录页
    handleUnauthorized()
    throw new ApiError(401, 'AUTH_FAILED', errorMsg || undefined, errorMsg || undefined)
  }
  if (!resp.ok) {
    // 403 强制改密：本地自愈并跳改密页；其余 401/403 等错误原样透出
    if (resp.status === 403 && errorMsg.includes('修改初始密码')) {
      await handleForcePasswordRequired()
    }
    throw new ApiError(resp.status, pickBizCode(body), errorMsg || undefined, errorMsg || undefined)
  }
  if (!body || !body.success || !body.data) {
    throw new ApiError(
      resp.status,
      body?.errorMsg ? pickBizCode(body) : 'INTERNAL_ERROR',
      errorMsg || undefined,
      errorMsg || undefined,
    )
  }
  return body.data
}

export { pickBizCode }
