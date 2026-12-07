import { resolveErrorMessage } from '../config'

export class ApiError extends Error {
  readonly status: number
  readonly bizCode: string
  readonly userMessage: string

  constructor(status: number, bizCode: string, detail?: string) {
    super(`API ${status} ${bizCode}${detail ? `: ${detail}` : ''}`)
    this.name = 'ApiError'
    this.status = status
    this.bizCode = bizCode
    this.userMessage = resolveErrorMessage(status, bizCode)
  }
}

/** SSE 30s 无任何消息判定僵死（文档 §4.6 连接管理） */
export class StallError extends Error {
  readonly userMessage = '连接超时：30 秒未收到服务消息，请重试'
  constructor() {
    super('SSE stall: no message within 30s')
    this.name = 'StallError'
  }
}
