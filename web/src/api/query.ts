/** 查询字符串参数值：null / undefined / 空字符串会被忽略 */
export type QueryValue = string | number | boolean | null | undefined

/**
 * 把分页 / 过滤参数拼装为查询字符串（不含前导 `?`）。
 *
 * 规则：跳过 null / undefined，字符串 trim 后为空则跳过，其余原样编码。
 * 这样调用方可以直接传可选过滤器，无需关心空值。
 */
export function buildQuery(params: Record<string, QueryValue>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined) continue
    const text = String(value).trim()
    if (!text) continue
    search.set(key, text)
  }
  return search.toString()
}
