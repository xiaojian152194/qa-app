import { describe, expect, it } from 'vitest'
import { createSseParser } from './sseParser'

const msg = (index: number) => JSON.stringify({ index, finish: index === 3 })

describe('createSseParser', () => {
  it('解析单行 data: 消息', () => {
    const p = createSseParser()
    expect(p.feed(`data: ${msg(1)}\n`)).toEqual([{ index: 1, finish: false }])
  })
  it('跨 chunk 的不完整行留在缓冲区', () => {
    const p = createSseParser()
    expect(p.feed(`data: {"ind`)).toEqual([])
    expect(p.feed(`ex":2,"finish":false}\n`)).toEqual([{ index: 2, finish: false }])
  })
  it('一次 feed 多行，忽略非 data 行与空行', () => {
    const p = createSseParser()
    const events = p.feed(`data: ${msg(1)}\n\n: comment\ndata: ${msg(3)}\n`)
    expect(events).toEqual([
      { index: 1, finish: false },
      { index: 3, finish: true },
    ])
  })
  it('兼容 CRLF', () => {
    const p = createSseParser()
    expect(p.feed(`data: ${msg(1)}\r\n`)).toEqual([{ index: 1, finish: false }])
  })
  it('data: 后为空白则跳过', () => {
    const p = createSseParser()
    expect(p.feed('data:   \n')).toEqual([])
  })
  it('flush 冲刷末尾无换行的数据', () => {
    const p = createSseParser()
    expect(p.feed(`data: ${msg(3)}`)).toEqual([])
    expect(p.flush()).toEqual([{ index: 3, finish: true }])
  })
  it('非法 JSON 抛出含行内容的错误', () => {
    const p = createSseParser()
    expect(() => p.feed('data: {bad}\n')).toThrow(/SSE/)
  })
})
