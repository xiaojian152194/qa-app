import { describe, expect, it } from 'vitest'
import {
  citationContent,
  citationPage,
  citationPositions,
  citationScore,
  citationTitle,
  normalizeCitations,
} from './citations'
import type { DocCitation, DocCitationBundle } from './types'

/** 真实接口（2026-12 实测）返回的 doc_citations 结构：外层是 { query, documents } 包装 */
const realBundle: DocCitationBundle = {
  query: '高教社有哪些教材',
  documents: [
    {
      type: 'Document',
      page_content: '参考文献VA 郑重声明 高等教育出版社依法对本书享有专有出版权。',
      metadata: {
        file_title: '63947-00',
        name: '63947-00',
        score: 106.28005,
        normalized_score: 0.7201935144705803,
        es_score: 0.7201935144705803,
        rerank_score: 0.6086375713348389,
        vec_score: 0.5689289109799038,
        doc_ref: {
          title: '63947-00',
          pageIndex: 247,
          content: '参考文献VA 郑重声明 高等教育出版社依法对本书享有专有出版权。',
          documentUrl: 'https://example.com/a.pdf',
          chunk_position: { page: 247, textContent: '郑重声明', textType: 'paragraph', textBbox: [0.1, 0.2, 0.5, 0.05] },
        },
      },
    },
  ],
}

/** 旧形态：元素本身就是文档（设计文档早期描述） */
const legacyDoc: DocCitation = {
  metadata: { file_title: '香料植物.pdf', pageIndex: 3, score: 86, rerank_score: 0.86 },
  page_content: '内容片段',
  type: 'Document',
}

describe('normalizeCitations', () => {
  it('展开 {query, documents} 包装结构', () => {
    const docs = normalizeCitations([realBundle])
    expect(docs).toHaveLength(1)
    expect(docs[0].metadata.file_title).toBe('63947-00')
  })

  it('documents 为空时返回空数组（不产生“未命名文档”）', () => {
    expect(normalizeCitations([{ query: 'x', documents: [] }])).toEqual([])
  })

  it('兼容旧形态（元素即文档）', () => {
    expect(normalizeCitations([legacyDoc])).toHaveLength(1)
  })

  it('多包装合并与脏数据过滤', () => {
    const docs = normalizeCitations([
      realBundle,
      { query: 'y', documents: [legacyDoc] },
      null as unknown as DocCitationBundle,
      { query: 'z' } as DocCitationBundle,
    ])
    expect(docs).toHaveLength(2)
  })

  it('空/非数组输入安全返回空数组', () => {
    expect(normalizeCitations(undefined)).toEqual([])
    expect(normalizeCitations(null)).toEqual([])
    expect(normalizeCitations([])).toEqual([])
  })
})

describe('citation 字段提取', () => {
  const doc = normalizeCitations([realBundle])[0]

  it('标题优先 file_title，其次 doc_ref.title / name', () => {
    expect(citationTitle(doc)).toBe('63947-00')

    const noFileTitle = normalizeCitations([
      { documents: [{ ...doc, metadata: { ...doc.metadata, file_title: '' } }] },
    ])[0]
    expect(citationTitle(noFileTitle)).toBe('63947-00') // 退回 doc_ref.title
  })

  it('页码取 doc_ref.pageIndex', () => {
    expect(citationPage(doc)).toBe(247)
  })

  it('分数用精排分换算百分制，避免 ES 原始分（106）溢出', () => {
    expect(citationScore(doc)).toBe(61) // 0.6086 * 100
    expect(citationScore(doc)).toBeLessThanOrEqual(100)
  })

  it('分数缺精排时退回归一化分/裁剪 score', () => {
    expect(citationScore({ metadata: { normalized_score: 0.72 }, page_content: '', type: 'Document' })).toBe(72)
    expect(citationScore({ metadata: { score: 86 }, page_content: '', type: 'Document' })).toBe(86)
    expect(citationScore({ metadata: { score: 180 }, page_content: '', type: 'Document' })).toBe(100)
    expect(citationScore({ metadata: {}, page_content: '', type: 'Document' })).toBe(0)
  })

  it('正文回退 doc_ref.content', () => {
    const noPageContent = normalizeCitations([
      { documents: [{ ...doc, page_content: '' }] },
    ])[0]
    expect(citationContent(noPageContent)).toContain('郑重声明')
  })

  it('定位信息从 doc_ref.chunk_position 取出', () => {
    const positions = citationPositions(doc)
    expect(positions).toHaveLength(1)
    expect(positions[0].page).toBe(247)
  })
})
