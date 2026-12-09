import type { ChunkPosition, DocCitation, DocCitationBundle } from './types'

/**
 * 把真实接口的 doc_citations 归一化为扁平的文档列表。
 *
 * 真实返回（2026-12 实测）为包装结构：
 *   `[{ query, documents: [{ metadata: {...}, page_content, type }] }]`
 * 早期文档描述为直接的文档数组，两种形态都要兼容；documents 为空时返回空数组。
 */
export function normalizeCitations(
  input: Array<DocCitation | DocCitationBundle> | null | undefined,
): DocCitation[] {
  if (!Array.isArray(input)) return []
  const result: DocCitation[] = []
  for (const item of input) {
    if (!item || typeof item !== 'object') continue
    const bundle = item as DocCitationBundle
    if (Array.isArray(bundle.documents)) {
      for (const doc of bundle.documents) {
        if (doc && typeof doc === 'object' && doc.metadata) result.push(doc)
      }
      continue
    }
    // 兼容旧形态：元素本身就是文档
    const direct = item as DocCitation
    if (direct.metadata) result.push(direct)
  }
  return result
}

/** 引用标题：真实接口的 file_title / doc_ref.title / name 都可能是文档名 */
export function citationTitle(citation: DocCitation): string {
  const meta = citation.metadata ?? {}
  const candidates = [meta.file_title, meta.doc_ref?.title, meta.name, meta.title]
  for (const value of candidates) {
    if (typeof value === 'string' && value.trim()) return value.trim()
  }
  return ''
}

/** 引用页码：真实接口放在 doc_ref.pageIndex，部分返回在 metadata.pageIndex */
export function citationPage(citation: DocCitation): number | undefined {
  const meta = citation.metadata ?? {}
  const candidates = [meta.doc_ref?.pageIndex, meta.pageIndex]
  for (const value of candidates) {
    const n = Number(value)
    if (Number.isFinite(n) && n > 0) return n
  }
  return undefined
}

/**
 * 展示用相关度（0~100）。
 * 真实接口的 score 是 ES 原始分（实测 84~131），不能直接当百分制；
 * 优先用精排分（0~1），其次归一化分，最后退化为裁剪后的 score。
 */
export function citationScore(citation: DocCitation): number {
  const meta = citation.metadata ?? {}
  const rerank = Number(meta.rerank_score)
  if (Number.isFinite(rerank) && rerank > 0) return Math.round(clamp01(rerank) * 100)
  const normalized = Number(meta.normalized_score)
  if (Number.isFinite(normalized) && normalized > 0) return Math.round(clamp01(normalized) * 100)
  const raw = Number(meta.score)
  if (Number.isFinite(raw) && raw > 0) return Math.round(Math.min(raw, 100))
  return 0
}

/** 引用正文：优先 page_content，其次 doc_ref.content / llm_content */
export function citationContent(citation: DocCitation): string {
  const meta = citation.metadata ?? {}
  const candidates = [citation.page_content, meta.doc_ref?.content, meta.llm_content, meta.content]
  for (const value of candidates) {
    if (typeof value === 'string' && value.trim()) return value.trim()
  }
  return ''
}

/** 定位信息可能放在 doc_ref.chunk_position 或 metadata.chunk_position */
export function citationPositions(citation: DocCitation): ChunkPosition[] {
  const meta = citation.metadata ?? {}
  const cp = meta.doc_ref?.chunk_position ?? meta.chunk_position
  if (!cp) return []
  return Array.isArray(cp) ? cp : [cp]
}

function clamp01(v: number): number {
  if (v < 0) return 0
  if (v > 1) return 1
  return v
}
