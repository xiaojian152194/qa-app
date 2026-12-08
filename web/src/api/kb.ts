import { ApiError } from './errors'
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
  const resp = await fetch('/api/kb/list', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ pageIndex, pageSize }),
  })
  const body = (await resp.json().catch(() => null)) as ApiEnvelope<KbListData> | null
  if (!resp.ok) {
    throw new ApiError(resp.status, pickBizCode(body))
  }
  if (!body || !body.success || !body.data) {
    throw new ApiError(resp.status, body?.errorMsg ? pickBizCode(body) : 'INTERNAL_ERROR', body?.errorMsg)
  }
  return body.data
}

export { pickBizCode }
