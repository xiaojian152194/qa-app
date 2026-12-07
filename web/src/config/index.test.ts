import { describe, expect, it } from 'vitest'
import { DEFAULT_ADVANCED_CONFIG, kbTypeText, resolveErrorMessage } from './index'

describe('resolveErrorMessage', () => {
  it('HTTP 状态码映射中文提示', () => {
    expect(resolveErrorMessage(401, '')).toContain('API Key')
    expect(resolveErrorMessage(403, '')).toContain('权限')
    expect(resolveErrorMessage(429, '')).toContain('频繁')
    expect(resolveErrorMessage(503, '')).toContain('不可用')
  })
  it('优先使用已知业务错误码', () => {
    expect(resolveErrorMessage(400, 'PARAM_INVALID')).toContain('参数')
  })
  it('未知错误回退默认文案并带 status', () => {
    expect(resolveErrorMessage(418, 'UNKNOWN_CODE')).toContain('418')
  })
})

describe('kbTypeText', () => {
  it('类型枚举映射', () => {
    expect(kbTypeText(1)).toBe('通用知识库')
    expect(kbTypeText(2)).toBe('项目知识库')
    expect(kbTypeText(3)).toBe('私有知识库')
    expect(kbTypeText(99)).toBe('未知类型(99)')
  })
})

describe('DEFAULT_ADVANCED_CONFIG', () => {
  it('与文档推荐默认值一致', () => {
    expect(DEFAULT_ADVANCED_CONFIG.embedding_config).toEqual({
      enable: true,
      top_k: 30,
      threshold: 0.52,
      doc_ids: [],
    })
    expect(DEFAULT_ADVANCED_CONFIG.rank_config.top_k).toBe(3)
    expect(DEFAULT_ADVANCED_CONFIG.knowledge_es_config.threshold).toBe(0.3)
  })
})
