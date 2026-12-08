import { describe, expect, it } from 'vitest'
import { ApiError, StallError } from './errors'

describe('ApiError', () => {
  it('携带 status /bizCode/ 用户可读文案', () => {
    const e = new ApiError(429, 'RATE_LIMIT')
    expect(e.status).toBe(429)
    expect(e.bizCode).toBe('RATE_LIMIT')
    expect(e.userMessage).toContain('频繁')
  })
  it('未知码回退通用文案', () => {
    expect(new ApiError(599, 'X').userMessage).toContain('599')
  })
  it('后端 errorMsg 优先作为 userMessage', () => {
    const e = new ApiError(400, 'PARAM_INVALID', undefined, '用户名或密码错误')
    expect(e.userMessage).toBe('用户名或密码错误')
    expect(e.bizCode).toBe('PARAM_INVALID')
  })
  it('errorMsg 为空时回退 config 映射', () => {
    expect(new ApiError(400, 'PARAM_INVALID', undefined, '   ').userMessage).toContain('参数')
    expect(new ApiError(403, '', undefined, '').userMessage).toContain('权限')
  })
})

describe('StallError', () => {
  it('固定僵死文案', () => {
    expect(new StallError().userMessage).toContain('超时')
  })
})
