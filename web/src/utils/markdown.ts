import MarkdownIt from 'markdown-it'

// html:false —— 转义原始 HTML，防 XSS；linkify 自动识别链接
const md = new MarkdownIt({ html: false, linkify: true, breaks: true })

export function renderMarkdown(text: string): string {
  if (!text) return ''
  return md.render(text)
}
