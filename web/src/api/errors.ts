import { resolveErrorMessage } from '../config'

export class ApiError extends Error {
  readonly status: number
  readonly bizCode: string
  readonly userMessage: string

  /**
   * @param status HTTP 状态码
   * @param bizCode 业务错误码（用于 config 映射兜底）
   * @param detail 追加到 Error.message 的调试信息
   * @param userMessage 后端 errorMsg 等可直接展示的文案，优先于配置映射
   */
  constructor(status: number, bizCode: string, detail?: string, userMessage?: string) {
    super(`API ${status} ${bizCode}${detail ? `: ${detail}` : ''}`)
    this.name = 'ApiError'
    this.status = status
    this.bizCode = bizCode
    const override = userMessage?.trim()
    this.userMessage = override ? override : resolveErrorMessage(status, bizCode)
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
