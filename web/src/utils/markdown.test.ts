import { describe, expect, it } from 'vitest'
import { renderMarkdown } from './markdown'

describe('renderMarkdown', () => {
  it('渲染加粗与代码块', () => {
    const html = renderMarkdown('**重点** 与 `code`')
    expect(html).toContain('<strong>重点</strong>')
    expect(html).toContain('<code>code</code>')
  })
  it('不渲染原始 HTML（防 XSS）', () => {
    const html = renderMarkdown('<script>alert(1)</script>')
    expect(html).not.toContain('<script>')
    expect(html).toContain('&lt;script&gt;')
  })
  it('空串返回空串', () => {
    expect(renderMarkdown('')).toBe('')
  })
})
