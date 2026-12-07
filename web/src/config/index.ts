import type { AdvancedConfig } from '../api/types'

/** 文档 §4.4 推荐默认检索配置 */
export const DEFAULT_ADVANCED_CONFIG: AdvancedConfig = {
  embedding_config: { enable: true, top_k: 30, threshold: 0.52, doc_ids: [] },
  doc_es_config: { enable: true, top_k: 30, doc_ids: [] },
  knowledge_es_config: { top_k: 10, threshold: 0.3 },
  rank_config: { enable: true, top_k: 3, threshold: 0.52 },
}

/** 用户输入长度上限（文档 §4.5.2：1~4000 字符） */
export const MAX_INPUT_LENGTH = 4000

const BIZ_ERROR_MESSAGES: Record<string, string> = {
  PARAM_INVALID: '请求参数非法，请检查输入内容',
  AUTH_FAILED: 'API Key 认证失败，请检查配置',
  PERMISSION_DENIED: '权限不足：API Key 与 appCode/workspacecode 不匹配',
  RESOURCE_NOT_FOUND: '请求的资源不存在',
  RATE_LIMIT: '请求过于频繁，请稍后重试',
  INTERNAL_ERROR: '服务内部错误，请稍后重试',
  GATEWAY_ERROR: '网关异常，请稍后重试',
  SERVICE_UNAVAILABLE: '服务暂不可用（可能在维护或索引重建），请稍后重试',
}

const HTTP_ERROR_MESSAGES: Record<number, string> = {
  400: BIZ_ERROR_MESSAGES.PARAM_INVALID,
  401: BIZ_ERROR_MESSAGES.AUTH_FAILED,
  403: BIZ_ERROR_MESSAGES.PERMISSION_DENIED,
  404: BIZ_ERROR_MESSAGES.RESOURCE_NOT_FOUND,
  429: BIZ_ERROR_MESSAGES.RATE_LIMIT,
  500: BIZ_ERROR_MESSAGES.INTERNAL_ERROR,
  502: BIZ_ERROR_MESSAGES.GATEWAY_ERROR,
  503: BIZ_ERROR_MESSAGES.SERVICE_UNAVAILABLE,
}

/** 将 HTTP 状态码 + 业务错误码解析为用户可读中文提示 */
export function resolveErrorMessage(status: number, bizCode: string): string {
  if (bizCode && BIZ_ERROR_MESSAGES[bizCode]) return BIZ_ERROR_MESSAGES[bizCode]
  if (HTTP_ERROR_MESSAGES[status]) return HTTP_ERROR_MESSAGES[status]
  return `请求失败（HTTP ${status}${bizCode ? ` / ${bizCode}` : ''}）`
}

export function kbTypeText(kbType: number): string {
  switch (kbType) {
    case 1:
      return '通用知识库'
    case 2:
      return '项目知识库'
    case 3:
      return '私有知识库'
    default:
      return `未知类型(${kbType})`
  }
}
