export interface SseParser {
  /** 喂入一段文本，返回本段解析出的事件对象数组 */
  feed: (chunk: string) => unknown[]
  /** 流结束时冲刷缓冲区（处理末尾无换行的行） */
  flush: () => unknown[]
}

function parseLine(line: string): unknown | undefined {
  if (!line.startsWith('data:')) return undefined
  const payload = line.slice(5).trim()
  if (!payload) return undefined
  try {
    return JSON.parse(payload)
  } catch (e) {
    throw new Error(`SSE 数据解析失败: ${payload.slice(0, 120)} (${(e as Error).message})`)
  }
}

export function createSseParser(): SseParser {
  let buffer = ''

  function drain(final: boolean): unknown[] {
    const lines = buffer.split('\n')
    // 非 final 时最后一段可能不完整，留在缓冲区
    buffer = final ? '' : (lines.pop() ?? '')
    const events: unknown[] = []
    for (const raw of lines) {
      const line = raw.endsWith('\r') ? raw.slice(0, -1) : raw
      const ev = parseLine(line)
      if (ev !== undefined) events.push(ev)
    }
    return events
  }

  return {
    feed(chunk: string) {
      buffer += chunk
      return drain(false)
    },
    flush() {
      return drain(true)
    },
  }
}
