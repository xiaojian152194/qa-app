import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { getQaRecord, listLoginRecords, listQaRecords } from './records'

const fetchMock = vi.fn()

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function requestUrl(callIndex = 0): string {
  return String(fetchMock.mock.calls[callIndex]?.[0] ?? '')
}

function queryOf(callIndex = 0): URLSearchParams {
  const url = requestUrl(callIndex)
  return new URLSearchParams(url.split('?')[1] ?? '')
}

describe('records api', () => {
  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('listQaRecords 拼装分页与全部过滤器并解包 data', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({
        success: true,
        data: { total: 2, list: [{ id: 11, question: '什么是语料库？' }] },
      }),
    )

    const data = await listQaRecords({
      page: 1,
      size: 10,
      user: 'admin@inspur.com',
      keyword: '语料库',
      from: '2026-01-01 00:00:00',
      to: '2026-12-31 23:59:59',
    })

    const query = queryOf()
    expect(requestUrl().startsWith('/api/qa-records?')).toBe(true)
    expect(query.get('page')).toBe('1')
    expect(query.get('size')).toBe('10')
    expect(query.get('user')).toBe('admin@inspur.com')
    expect(query.get('keyword')).toBe('语料库')
    expect(query.get('from')).toBe('2026-01-01 00:00:00')
    expect(query.get('to')).toBe('2026-12-31 23:59:59')
    expect(data.total).toBe(2)
    expect(data.list[0]?.id).toBe(11)
  })

  it('listQaRecords 省略可选空过滤器', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ success: true, data: { total: 0, list: [] } }))

    await listQaRecords({ page: 3, size: 50, keyword: '  ', from: '', to: '' })

    const query = queryOf()
    expect(query.has('user')).toBe(false)
    expect(query.has('keyword')).toBe(false)
    expect(query.has('from')).toBe(false)
    expect(query.has('to')).toBe(false)
    expect(query.get('page')).toBe('3')
  })

  it('getQaRecord 请求详情接口并返回 citationsJson', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({
        success: true,
        data: { id: 42, question: 'q', answer: 'a', citationsJson: '[{"metadata":{}}]' },
      }),
    )

    const detail = await getQaRecord(42)

    expect(requestUrl()).toBe('/api/qa-records/42')
    expect(detail.citationsJson).toBe('[{"metadata":{}}]')
  })

  it('listLoginRecords 传递 success=false 与 user 过滤', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ success: true, data: { total: 0, list: [] } }),
    )

    await listLoginRecords({
      page: 1,
      size: 10,
      user: 'user8',
      success: false,
      from: '2026-06-01 00:00:00',
      to: '2026-06-30 23:59:59',
    })

    const query = queryOf()
    expect(requestUrl().startsWith('/api/login-records?')).toBe(true)
    expect(query.get('success')).toBe('false')
    expect(query.get('user')).toBe('user8')
    expect(query.get('from')).toBe('2026-06-01 00:00:00')
    expect(query.get('to')).toBe('2026-06-30 23:59:59')
  })

  it('listLoginRecords 未选择结果时不拼接 success', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ success: true, data: { total: 0, list: [] } }),
    )

    await listLoginRecords({ page: 1, size: 10 })

    const query = queryOf()
    expect(query.has('success')).toBe(false)
    expect(query.has('user')).toBe(false)
  })
})
