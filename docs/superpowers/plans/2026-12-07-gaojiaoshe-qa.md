# 高教社智能问答 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 基于 SFM 平台 RAG 接口，构建名为「高教社智能问答」的 Vue3 + antdv-next 单页应用：经典对话式流式问答页 + 知识库列表页。

**Architecture:** Vite + Vue 3（`<script setup>` + TS）+ antdv-next + Pinia + Vue Router。鉴权头由 Vite dev proxy 在 Node 侧注入（密钥不进浏览器）。SSE 用 fetch + ReadableStream 自解析。会话持久化到 localStorage。

**Tech Stack:** Vite 6+, Vue 3.5+, TypeScript, antdv-next 1.x, Pinia, Vue Router 4, markdown-it, Vitest（只测纯逻辑与 store，组件不做单测）。

**Spec:** `docs/superpowers/specs/2026-12-07-gaojiaoshe-qa-design.md`

**通用约定：**
- 工作目录为仓库根目录（`D:\develop\企业云高教社语料库`）。
- 若无全局 pnpm，用 corepack 或环境自带 pnpm 执行；下文统一写 `pnpm`。
- 每个 Task 完成后按步骤 commit；提交信息用中文。
- 所有前端代码目录为 `web/`（与设计文档 §3 的 `src/` 对应，即 `web/src/…`）。

---

### Task 1: 工程脚手架

**Files:**
- Create: `web/package.json`、`web/vite.config.ts`、`web/tsconfig.json`、`web/tsconfig.node.json`、`web/index.html`、`web/src/main.ts`、`web/src/App.vue`、`web/src/vite-env.d.ts`
- Create: `.gitignore`（仓库根）、`web/.env.local`

- [ ] **Step 1: 创建 package.json**

`web/package.json`：

```json
{
  "name": "gaojiaoshe-qa",
  "private": true,
  "version": "0.1.0",
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vue-tsc -b && vite build",
    "test": "vitest run"
  },
  "dependencies": {
    "@antdv-next/icons": "^1.0.0",
    "antdv-next": "^1.0.0",
    "markdown-it": "^14.1.0",
    "pinia": "^3.0.0",
    "vue": "^3.5.0",
    "vue-router": "^4.5.0"
  },
  "devDependencies": {
    "@types/markdown-it": "^14.1.0",
    "@vitejs/plugin-vue": "^5.2.0",
    "typescript": "~5.6.0",
    "vite": "^6.0.0",
    "vitest": "^3.0.0",
    "vue-tsc": "^2.2.0"
  }
}
```

- [ ] **Step 2: 创建 vite.config.ts（含代理鉴权注入）**

`web/vite.config.ts`：

```ts
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  // '': 读取所有环境变量（含非 VITE_ 前缀的密钥）
  const env = loadEnv(mode, process.cwd(), '')
  const gateway = 'https://ai-yuliao.hep.com.cn'
  const auth = `Bearer ${env.SFM_APP_KEY ?? ''}`
  return {
    plugins: [vue()],
    server: {
      proxy: {
        '/api/chat': {
          target: gateway,
          changeOrigin: true,
          secure: true,
          rewrite: p =>
            p.replace(/^\/api\/chat/, '/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/opentrek-chat'),
          configure: proxy => {
            proxy.on('proxyReq', proxyReq => {
              proxyReq.setHeader('Authorization', auth)
              proxyReq.setHeader('appCode', env.SFM_APP_CODE ?? '')
            })
          },
        },
        '/api/kb': {
          target: gateway,
          changeOrigin: true,
          secure: true,
          rewrite: p =>
            p.replace(/^\/api\/kb/, '/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/kortex/api/kb'),
          configure: proxy => {
            proxy.on('proxyReq', proxyReq => {
              proxyReq.setHeader('Authorization', auth)
              proxyReq.setHeader('x-sfm-workspacecode', env.SFM_WORKSPACE_CODE ?? '')
            })
          },
        },
      },
    },
  }
})
```

- [ ] **Step 3: 创建其余脚手架文件**

`web/tsconfig.json`：

```json
{
  "compilerOptions": {
    "target": "ES2020",
    "useDefineForClassFields": true,
    "module": "ESNext",
    "lib": ["ES2020", "DOM", "DOM.Iterable"],
    "skipLibCheck": true,
    "moduleResolution": "bundler",
    "allowImportingTsExtensions": true,
    "resolveJsonModule": true,
    "isolatedModules": true,
    "noEmit": true,
    "jsx": "preserve",
    "strict": true,
    "noUnusedLocals": true,
    "noUnusedParameters": true,
    "noFallthroughCasesInSwitch": true,
    "types": ["vite/client"]
  },
  "include": ["src/**/*.ts", "src/**/*.d.ts", "src/**/*.vue"]
}
```

`web/tsconfig.node.json`:

```json
{
  "compilerOptions": {
    "composite": true,
    "skipLibCheck": true,
    "module": "ESNext",
    "moduleResolution": "bundler",
    "allowSyntheticDefaultImports": true,
    "strict": true
  },
  "include": ["vite.config.ts"]
}
```

> 注：`build` 脚本用 `vue-tsc -b` 需 tsconfig 里有 references；为简单起见，`vue-tsc -b` 改为 `vue-tsc --noEmit -p tsconfig.json`。将 package.json 的 build 改为：`"build": "vue-tsc --noEmit -p tsconfig.json && vite build"`。

`web/index.html`：

```html
<!doctype html>
<html lang="zh-CN">
  <head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>高教社智能问答</title>
  </head>
  <body>
    <div id="app"></div>
    <script type="module" src="/src/main.ts"></script>
  </body>
</html>
```

`web/src/vite-env.d.ts`：

```ts
/// <reference types="vite/client" />
declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<{}, {}, any>
  export default component
}
```

`web/src/main.ts`（占位，Task 7 完善路由挂载前的最小可运行版）：

```ts
import { createApp } from 'vue'
import App from './App.vue'
import 'antdv-next/dist/reset.css'

createApp(App).mount('#app')
```

`web/src/App.vue`（占位，Task 7 替换）：

```vue
<template>
  <div>高教社智能问答</div>
</template>
```

`web/.env.local`：

```dotenv
SFM_APP_KEY=<真实 API Key，勿提交>
SFM_APP_CODE=<真实 appCode，勿提交>
SFM_WORKSPACE_CODE=<真实 workspacecode，按实测结果配置>
```

仓库根 `.gitignore`：

```gitignore
node_modules/
dist/
.env.local
~$*
```

- [ ] **Step 4: 安装依赖并验证启动**

```bash
cd web && pnpm install
pnpm dev
```

预期：Vite 启动，浏览器打开显示「高教社智能问答」，控制台无报错。Ctrl+C 停止。

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "chore: Vite+Vue3+antdv-next 工程脚手架与鉴权代理"
```

---

### Task 2: API 类型定义

**Files:**
- Create: `web/src/api/types.ts`

- [ ] **Step 1: 编写类型定义（逐字段对应 API 文档 §3.4~§4.12）**

`web/src/api/types.ts`：

```ts
/** ── 接口一：知识库列表 ── */
export interface KbItem {
  id: number
  code: string
  name: string
  kbType: 1 | 2 | 3 | number
  description: string
  projectCode: string
  disableFlag: 0 | 1 | number
  createTime: string
  createUser: string
  updateTime: string
  updateUser: string
}

export interface KbListData {
  total: number
  current: number
  pageSize: number
  list: KbItem[]
}

export interface ApiEnvelope<T> {
  success: boolean
  errorMsg: string
  data: T | null
}

/** ── 接口二：RAG 问答请求体 ── */
export interface ChatRequestMessage {
  role: 'user'
  content: string
}

export interface EmbeddingConfig {
  enable: boolean
  top_k: number
  threshold: number
  doc_ids: string[]
}

export interface DocEsConfig {
  enable: boolean
  top_k: number
  doc_ids: string[]
}

export interface KnowledgeEsConfig {
  top_k: number
  threshold: number
}

export interface RankConfig {
  enable: boolean
  top_k: number
  threshold: number
}

export interface AdvancedConfig {
  embedding_config: EmbeddingConfig
  doc_es_config: DocEsConfig
  knowledge_es_config: KnowledgeEsConfig
  rank_config: RankConfig
}

export interface ChatRequestBody {
  messages: ChatRequestMessage[]
  stream: boolean
  advanced_config?: AdvancedConfig
}

/** ── SSE 单条消息外层 ── */
export interface SseMessage {
  id: string // 会话 sessionId
  app_id: string
  action_id: string
  index: number
  created_time: number
  status_code: 'SUCCESS' | 'ERROR' | string
  version: string
  model: string
  prompt_tokens: number
  completion_tokens: number
  total_tokens: number
  finish: boolean
  debug_info_map?: Record<string, unknown>
  message?: {
    role: 'assistant'
    type: SseMessageType
    action_id: string
    features: SseFeatures
    content: string
  }
}

export type SseMessageType =
  | 'progress'
  | 'search_citations'
  | 'doc_citations'
  | 'text_citations'
  | 'statistics'
  | 'error'
  | string

export interface SearchCitation {
  documents: unknown[]
  query: string
}

export interface TextCitation {
  query: string
  text: string
}

export interface ChunkPosition {
  page: number
  textContent: string
  textType: 'line' | 'paragraph' | string
  textBbox: [number, number, number, number] // [x, y, width, height] 0~1 相对坐标
}

export interface CitationMetadata {
  id?: string
  out_record_id?: string
  file_code?: string
  file_title?: string
  title?: string
  pageIndex?: number
  page_content?: string
  llm_content?: string
  content?: string
  documentUrl?: string
  vec_score?: number
  es_score?: number
  normalized_score?: number
  rerank_score?: number
  score?: number // 0~100 综合展示分
  chunk_position?: ChunkPosition | ChunkPosition[]
  [key: string]: unknown
}

export interface DocCitation {
  metadata: CitationMetadata
  page_content: string
  type: 'Document' | string
}

export interface Statistics {
  first_token_rt: number // ms
  tokens_per_sec: number
  total_tokens: number
  response_time: number // ms
}

export interface SseFeatures {
  progress?: string
  search_citations?: SearchCitation[]
  doc_citations?: DocCitation[]
  text_citations?: TextCitation[]
  first_token_rt?: number
  tokens_per_sec?: number
  total_tokens?: number
  response_time?: number
  [key: string]: unknown
}
```

- [ ] **Step 2: 类型检查通过**

```bash
cd web && pnpm exec vue-tsc --noEmit -p tsconfig.json
```

预期：无错误输出。

- [ ] **Step 3: Commit**

```bash
git add -A && git commit -m "feat(api): SFM 接口类型定义"
```

---

### Task 3: 全局配置（错误码映射 + 默认检索参数）

**Files:**
- Create: `web/src/config/index.ts`
- Test: `web/src/config/index.test.ts`

- [ ] **Step 1: 先写失败的测试**

`web/src/config/index.test.ts`：

```ts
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
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd web && pnpm test
```

预期：FAIL（模块 `./index` 不存在）。

- [ ] **Step 3: 实现 config/index.ts**

`web/src/config/index.ts`：

```ts
import type { AdvancedConfig } from '../api/types'

/** 文档 §4.4 推荐默认检索配置 */
export const DEFAULT_ADVANCED_CONFIG: AdvancedConfig = {
  embedding_config: { enable: true, top_k: 30, threshold: 0.52, doc_ids: [] },
  doc_es_config: { enable: true, top_k: 30, doc_ids: [] },
  knowledge_es_config: { top_k: 10, threshold: 0.3 },
  rank_config: { enable: true, top_k: 3, threshold: 0.52 },
}

/** 用户输入长度上限（文档 §4.5.2：1~4000 字符） */
export const MAX_INPUT_LENGTH = 4000

const BIZ_ERROR_MESSAGES: Record<string, string> = {
  PARAM_INVALID: '请求参数非法，请检查输入内容',
  AUTH_FAILED: 'API Key 认证失败，请检查配置',
  PERMISSION_DENIED: '权限不足：API Key 与 appCode/workspacecode 不匹配',
  RESOURCE_NOT_FOUND: '请求的资源不存在',
  RATE_LIMIT: '请求过于频繁，请稍后重试',
  INTERNAL_ERROR: '服务内部错误，请稍后重试',
  GATEWAY_ERROR: '网关异常，请稍后重试',
  SERVICE_UNAVAILABLE: '服务暂不可用（可能在维护或索引重建），请稍后重试',
}

const HTTP_ERROR_MESSAGES: Record<number, string> = {
  400: BIZ_ERROR_MESSAGES.PARAM_INVALID,
  401: BIZ_ERROR_MESSAGES.AUTH_FAILED,
  403: BIZ_ERROR_MESSAGES.PERMISSION_DENIED,
  404: BIZ_ERROR_MESSAGES.RESOURCE_NOT_FOUND,
  429: BIZ_ERROR_MESSAGES.RATE_LIMIT,
  500: BIZ_ERROR_MESSAGES.INTERNAL_ERROR,
  502: BIZ_ERROR_MESSAGES.GATEWAY_ERROR,
  503: BIZ_ERROR_MESSAGES.SERVICE_UNAVAILABLE,
}

/** 将 HTTP 状态码 + 业务错误码解析为用户可读中文提示 */
export function resolveErrorMessage(status: number, bizCode: string): string {
  if (bizCode && BIZ_ERROR_MESSAGES[bizCode]) return BIZ_ERROR_MESSAGES[bizCode]
  if (HTTP_ERROR_MESSAGES[status]) return HTTP_ERROR_MESSAGES[status]
  return `请求失败（HTTP ${status}${bizCode ? ` / ${bizCode}` : ''}）`
}

export function kbTypeText(kbType: number): string {
  switch (kbType) {
    case 1:
      return '通用知识库'
    case 2:
      return '项目知识库'
    case 3:
      return '私有知识库'
    default:
      return `未知类型(${kbType})`
  }
}
```

- [ ] **Step 4: 运行测试确认通过**

```bash
cd web && pnpm test
```

预期：3 个 describe 全部 PASS。

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(config): 错误码映射与默认检索参数"
```

---

### Task 4: SSE 行解析器（纯函数，TDD）

**Files:**
- Create: `web/src/api/sseParser.ts`
- Test: `web/src/api/sseParser.test.ts`

- [ ] **Step 1: 先写失败的测试**

`web/src/api/sseParser.test.ts`：

```ts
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
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd web && pnpm test
```

预期：FAIL（`./sseParser` 不存在）。

- [ ] **Step 3: 实现 sseParser.ts**

`web/src/api/sseParser.ts`：

```ts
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
```

- [ ] **Step 4: 运行测试确认通过**

```bash
cd web && pnpm test
```

预期：7 个用例全部 PASS。

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(api): SSE 行解析器"
```

---

### Task 5: API 封装（kb/list + completions 流式客户端）

**Files:**
- Create: `web/src/api/errors.ts`、`web/src/api/kb.ts`、`web/src/api/chat.ts`
- Test: `web/src/api/errors.test.ts`

- [ ] **Step 1: 先写 errors 的测试**

`web/src/api/errors.test.ts`：

```ts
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
})

describe('StallError', () => {
  it('固定僵死文案', () => {
    expect(new StallError().userMessage).toContain('超时')
  })
})
```

- [ ] **Step 2: 运行确认失败**

```bash
cd web && pnpm test
```

预期：FAIL（`./errors` 不存在）。

- [ ] **Step 3: 实现 errors.ts**

`web/src/api/errors.ts`：

```ts
import { resolveErrorMessage } from '../config'

export class ApiError extends Error {
  readonly status: number
  readonly bizCode: string
  readonly userMessage: string

  constructor(status: number, bizCode: string, detail?: string) {
    super(`API ${status} ${bizCode}${detail ? `: ${detail}` : ''}`)
    this.name = 'ApiError'
    this.status = status
    this.bizCode = bizCode
    this.userMessage = resolveErrorMessage(status, bizCode)
  }
}

/** SSE 30s 无任何消息判定僵死（文档 §4.6 连接管理） */
export class StallError extends Error {
  readonly userMessage = '连接超时：30 秒未收到服务消息，请重试'
  constructor() {
    super('SSE stall: no message within 30s')
    this.name = 'StallError'
  }
}
```

- [ ] **Step 4: 实现 kb.ts**

`web/src/api/kb.ts`：

```ts
import { ApiError } from './errors'
import type { ApiEnvelope, KbListData } from './types'

/** 从响应体里尽力提取业务错误码 */
function pickBizCode(body: unknown): string {
  if (body && typeof body === 'object') {
    const b = body as Record<string, unknown>
    if (typeof b.errorCode === 'string') return b.errorCode
    if (typeof b.code === 'string') return b.code
    if (typeof b.errorMsg === 'string' && b.errorMsg) return b.errorMsg
  }
  return ''
}

export async function fetchKbList(pageIndex: number, pageSize: number): Promise<KbListData> {
  const resp = await fetch('/api/kb/list', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ pageIndex, pageSize }),
  })
  const body = (await resp.json().catch(() => null)) as ApiEnvelope<KbListData> | null
  if (!resp.ok) {
    throw new ApiError(resp.status, pickBizCode(body))
  }
  if (!body || !body.success || !body.data) {
    throw new ApiError(resp.status, body?.errorMsg ? pickBizCode(body) : 'INTERNAL_ERROR', body?.errorMsg)
  }
  return body.data
}

export { pickBizCode }
```

- [ ] **Step 5: 实现 chat.ts（流式客户端）**

要求：POST + fetch ReadableStream；按外层 `index` 去重；30s 僵死看门狗；HTTP 429 按 Retry-After 重试一次；`finish=true` 结束；支持外部 AbortSignal（停止按钮）。

`web/src/api/chat.ts`：

```ts
import { ApiError, StallError } from './errors'
import { pickBizCode } from './kb'
import { createSseParser } from './sseParser'
import type { AdvancedConfig, SseMessage } from './types'

export interface StreamOptions {
  content: string
  /** 多轮上下文透传（首次不送） */
  sessionId?: string
  advancedConfig?: AdvancedConfig
  /** 外部中止（停止按钮） */
  signal?: AbortSignal
}

export interface StreamHandlers {
  onMessage: (msg: SseMessage) => void
}

const STALL_TIMEOUT_MS = 30_000
const MAX_429_RETRIES = 1

async function readStream(resp: Response, onMessage: (m: SseMessage) => void, stall: { poke: () => void }) {
  if (!resp.body) throw new ApiError(resp.status, 'INTERNAL_ERROR', 'empty body')
  const reader = resp.body.getReader()
  const decoder = new TextDecoder()
  const parser = createSseParser()
  const seen = new Set<number>()
  let finished = false

  const handle = (raw: unknown) => {
    const msg = raw as SseMessage
    if (typeof msg.index === 'number') {
      if (seen.has(msg.index)) return // 断线重连可能重复，按 index 去重
      seen.add(msg.index)
    }
    if (msg.finish) finished = true
    onMessage(msg)
  }

  try {
    for (;;) {
      stall.poke()
      const { done, value } = await reader.read()
      if (done) break
      stall.poke()
      const events = [...parser.feed(decoder.decode(value, { stream: true }))]
      events.forEach(handle)
      if (finished) break
    }
    parser.flush().forEach(handle)
  } finally {
    reader.releaseLock()
  }
}

async function requestOnce(opts: StreamOptions, headers: Record<string, string>): Promise<Response> {
  return fetch('/api/chat/v2/completions', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      ...(opts.sessionId ? { 'x-session-id': opts.sessionId } : {}),
      ...headers,
    },
    body: JSON.stringify({
      messages: [{ role: 'user', content: opts.content }],
      stream: true,
      ...(opts.advancedConfig ? { advanced_config: opts.advancedConfig } : {}),
    }),
    signal: opts.signal ?? null,
  })
}

export async function streamCompletion(opts: StreamOptions, handlers: StreamHandlers): Promise<void> {
  const controller = new AbortController()
  const signal = opts.signal ?? controller.signal

  // 30s 僵死看门狗：每次收到数据重置
  let watchdog: ReturnType<typeof setTimeout> | undefined
  const arm = () => {
    if (opts.signal) return // 外部托管 signal 时仍启用看门狗，用独立 controller 会复杂化；这里直接 abort 外部传入 signal 不可行，故抛 StallError 由上层决定
  }
  const stall = {
    poke: () => {
      clearTimeout(watchdog)
      watchdog = setTimeout(() => controller.abort(), STALL_TIMEOUT_MS)
    },
  }
  void arm
  stall.poke()

  const effectiveSignal = opts.signal
    ? mergeSignals(opts.signal, controller.signal)
    : controller.signal

  try {
    for (let attempt = 0; ; attempt++) {
      const resp = await requestOnce({ ...opts, signal: effectiveSignal }, {})
      if (resp.status === 429 && attempt < MAX_429_RETRIES) {
        const retryAfter = Number(resp.headers.get('Retry-After') ?? resp.headers.get('X-RateLimit-Retry-After') ?? 30)
        await sleep(Math.min(retryAfter, 120) * 1000, effectiveSignal)
        continue
      }
      if (!resp.ok) {
        const body = await resp.json().catch(() => null)
        throw new ApiError(resp.status, pickBizCode(body))
      }
      await readStream(resp, handlers.onMessage, stall)
      return
    }
  } catch (e) {
    if ((e as Error).name === 'AbortError') {
      if (controller.signal.aborted && !(opts.signal?.aborted)) throw new StallError()
      throw e // 用户主动停止
    }
    throw e
  } finally {
    clearTimeout(watchdog)
  }
}

function sleep(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    const t = setTimeout(() => {
      signal?.removeEventListener('abort', onAbort)
      resolve()
    }, ms)
    const onAbort = () => {
      clearTimeout(t)
      reject(new DOMException('aborted', 'AbortError'))
    }
    signal?.addEventListener('abort', onAbort, { once: true })
  })
}

/** 合并两个 AbortSignal（用户停止 + 僵死看门狗） */
function mergeSignals(a: AbortSignal, b: AbortSignal): AbortSignal {
  const c = new AbortController()
  const fire = () => c.abort()
  if (a.aborted || b.aborted) {
    c.abort()
    return c.signal
  }
  a.addEventListener('abort', fire, { once: true })
  b.addEventListener('abort', fire, { once: true })
  return c.signal
}
```

- [ ] **Step 6: 测试 + 类型检查通过**

```bash
cd web && pnpm test && pnpm exec vue-tsc --noEmit -p tsconfig.json
```

预期：errors 测试 PASS；类型检查无错误。

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "feat(api): kb/list 封装与 SSE 流式客户端"
```

---

### Task 6: Markdown 渲染工具

**Files:**
- Create: `web/src/utils/markdown.ts`
- Test: `web/src/utils/markdown.test.ts`

- [ ] **Step 1: 先写失败的测试**

`web/src/utils/markdown.test.ts`：

```ts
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
```

- [ ] **Step 2: 运行确认失败**

```bash
cd web && pnpm test
```

预期：FAIL（模块不存在）。

- [ ] **Step 3: 实现 markdown.ts**

`web/src/utils/markdown.ts`：

```ts
import MarkdownIt from 'markdown-it'

// html:false —— 转义原始 HTML，防 XSS；linkify 自动识别链接
const md = new MarkdownIt({ html: false, linkify: true, breaks: true })

export function renderMarkdown(text: string): string {
  if (!text) return ''
  return md.render(text)
}
```

- [ ] **Step 4: 运行确认通过**

```bash
cd web && pnpm test
```

预期：3 个用例 PASS。

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(utils): Markdown 渲染（html:false 防 XSS）"
```

---

### Task 7: 聊天 store（会话管理 + 流式状态，TDD）

**Files:**
- Create: `web/src/stores/chat.ts`
- Test: `web/src/stores/chat.test.ts`

- [ ] **Step 1: 先写失败的测试**

`web/src/stores/chat.test.ts`（node 环境，用内存 localStorage shim）：

```ts
import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

// localStorage shim（node 环境）
class MemStorage {
  private m = new Map<string, string>()
  getItem = (k: string) => this.m.get(k) ?? null
  setItem = (k: string, v: string) => void this.m.set(k, v)
  removeItem = (k: string) => void this.m.delete(k)
  clear = () => this.m.clear()
}
;(globalThis as Record<string, unknown>).localStorage = new MemStorage()
;(globalThis as Record<string, unknown>).sessionStorage = new MemStorage() // node 环境可选链护不住未声明标识符，需 shim

import { useChatStore, type DocCitationFixture } from './chat'

const citation: DocCitationFixture = {
  metadata: { file_title: '香料植物.pdf', pageIndex: 3, score: 86 },
  page_content: '内容片段',
  type: 'Document',
}

describe('useChatStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    sessionStorage?.clear?.()
  })

  it('新建会话成为当前会话，标题默认新对话', () => {
    const s = useChatStore()
    const sess = s.createSession()
    expect(s.activeSession?.id).toBe(sess.id)
    expect(sess.title).toBe('新对话')
    expect(sess.messages).toEqual([])
  })

  it('首条用户消息把会话标题改为前 20 字', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('这是一条超过二十个字符的用户提问内容用于测试标题截断逻辑')
    expect(s.activeSession?.title.length).toBe(20)
    expect(s.activeSession?.title).toContain('这是一条')
  })

  it('startAssistantMessage 返回占位消息，streaming 状态为 true', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('问题')
    const m = s.startAssistantMessage()
    expect(m.status).toBe('streaming')
    expect(s.streaming).toBe(true)
    expect(s.activeSession?.messages[s.activeSession.messages.length - 1]?.role).toBe('assistant') // .at() 需 ES2022 lib，此处用下标
  })

  it('onSseMessage 处理 progress / text_citations / doc_citations / statistics / sessionId', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('问题')
    const m = s.startAssistantMessage()

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 1,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'progress', action_id: '', features: { progress: '检索知识词...' }, content: '' },
    } as never)
    expect(m.stages).toEqual(['检索知识词...'])
    expect(s.activeSession?.serverSessionId).toBe('sess-abc')

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 2,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'text_citations', action_id: '', features: { text_citations: [{ query: '', text: '香料' }] }, content: '' },
    } as never)
    expect(m.content).toBe('香料')

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 3,
      finish: false,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'doc_citations', action_id: '', features: { doc_citations: [citation] }, content: '' },
    } as never)
    expect(m.citations).toHaveLength(1)

    s.onSseMessage(m, {
      id: 'sess-abc',
      index: 4,
      finish: true,
      status_code: 'SUCCESS',
      message: { role: 'assistant', type: 'statistics', action_id: '', features: { first_token_rt: 500, tokens_per_sec: 20, total_tokens: 100, response_time: 3000 }, content: '' },
    } as never)
    expect(m.statistics?.firstTokenRt).toBe(500)
  })

  it('finishAssistantMessage 落库到 localStorage', () => {
    const s = useChatStore()
    s.createSession()
    s.appendUserMessage('问题')
    const m = s.startAssistantMessage()
    m.content = '回答'
    s.finishAssistantMessage(m)
    expect(m.status).toBe('done')
    expect(s.streaming).toBe(false)
    const raw = localStorage.getItem('gjswz-qa-sessions')
    expect(raw).toBeTruthy()
    expect(raw).toContain('问题')
    expect(raw).toContain('回答')
  })

  it('loadFromStorage 恢复会话', () => {
    localStorage.setItem(
      'gjswz-qa-sessions',
      JSON.stringify([{ id: 'x1', title: '旧会话', messages: [], createdAt: 1, updatedAt: 1 }]),
    )
    const s = useChatStore()
    s.loadFromStorage()
    expect(s.sessions).toHaveLength(1)
    expect(s.sessions[0].title).toBe('旧会话')
  })

  it('deleteSession 移除会话并切换 active', () => {
    const s = useChatStore()
    const a = s.createSession()
    const b = s.createSession()
    expect(s.activeSession?.id).toBe(b.id)
    s.deleteSession(b.id)
    expect(s.sessions.map(x => x.id)).toEqual([a.id])
    expect(s.activeSession?.id).toBe(a.id)
  })
})
```

> 注：`DocCitationFixture` 仅为测试类型别名，在 store 中 `export type DocCitationFixture = DocCitation`。

- [ ] **Step 2: 运行确认失败**

```bash
cd web && pnpm test
```

预期：FAIL（`./chat` 不存在）。

- [ ] **Step 3: 实现 chat store**

`web/src/stores/chat.ts`：

```ts
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { streamCompletion } from '../api/chat'
import { ApiError, StallError } from '../api/errors'
import { DEFAULT_ADVANCED_CONFIG } from '../config'
import type { DocCitation, SseMessage } from '../api/types'

export type DocCitationFixture = DocCitation // 兼容测试引用

export interface NormalizedStatistics {
  firstTokenRt: number
  tokensPerSec: number
  totalTokens: number
  responseTime: number
}

export interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  stages: string[] // progress 阶段，按出现顺序
  citations: DocCitation[]
  statistics?: NormalizedStatistics
  status: 'streaming' | 'done' | 'error'
  error?: string
}

export interface ChatSession {
  id: string
  serverSessionId?: string
  title: string
  messages: ChatMessage[]
  createdAt: number
  updatedAt: number
}

const STORAGE_KEY = 'gjswz-qa-sessions'
const MAX_TITLE_LEN = 20

function uuid(): string {
  return crypto.randomUUID?.() ?? `id-${Date.now()}-${Math.random().toString(36).slice(2)}`
}

export const useChatStore = defineStore('chat', () => {
  const sessions = ref<ChatSession[]>([])
  const activeId = ref<string>('')
  const streaming = ref(false)
  let abortController: AbortController | null = null

  const activeSession = computed(() => sessions.value.find(s => s.id === activeId.value))

  function persist() {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(sessions.value))
  }

  function loadFromStorage() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY)
      if (!raw) return
      const list = JSON.parse(raw) as ChatSession[]
      if (Array.isArray(list)) {
        sessions.value = list
        activeId.value = list[0]?.id ?? ''
      }
    } catch {
      // 本地数据损坏则忽略
    }
  }

  function createSession(): ChatSession {
    const now = Date.now()
    const sess: ChatSession = { id: uuid(), title: '新对话', messages: [], createdAt: now, updatedAt: now }
    sessions.value.unshift(sess)
    activeId.value = sess.id
    persist()
    return sess
  }

  function ensureSession(): ChatSession {
    return activeSession.value ?? createSession()
  }

  function deleteSession(id: string) {
    const idx = sessions.value.findIndex(s => s.id === id)
    if (idx < 0) return
    sessions.value.splice(idx, 1)
    if (activeId.value === id) activeId.value = sessions.value[0]?.id ?? ''
    persist()
  }

  function renameSession(id: string, title: string) {
    const s = sessions.value.find(x => x.id === id)
    if (s && title.trim()) {
      s.title = title.trim().slice(0, MAX_TITLE_LEN)
      persist()
    }
  }

  function touch(m?: ChatMessage) {
    // 传了 m 但找不到所属会话（流式中被删除）→ 直接 no-op，不误打 active 会话
    const s = m ? findSessionOf(m) : activeSession.value
    if (s) s.updatedAt = Date.now()
  }

  /** 从消息反查所属会话（流式期间 active 可能已被用户切换/删除） */
  function findSessionOf(m: ChatMessage): ChatSession | undefined {
    return sessions.value.find(s => s.messages.some(x => x.id === m.id))
  }

  function appendUserMessage(content: string): ChatMessage {
    const sess = ensureSession()
    if (sess.messages.length === 0) sess.title = content.slice(0, MAX_TITLE_LEN)
    const m: ChatMessage = { id: uuid(), role: 'user', content, stages: [], citations: [], status: 'done' }
    sess.messages.push(m)
    touch(sess)
    persist()
    return sess.messages[sess.messages.length - 1] // 经 reactive proxy 读回，保证后续变异可触发 UI
  }

  function startAssistantMessage(): ChatMessage {
    const sess = ensureSession()
    const m: ChatMessage = { id: uuid(), role: 'assistant', content: '', stages: [], citations: [], status: 'streaming' }
    sess.messages.push(m)
    streaming.value = true
    touch(sess)
    return sess.messages[sess.messages.length - 1] // 经 reactive proxy 读回
  }

  /** SSE 单条消息 → 更新 assistant 占位消息（按文档 §4.6 时序） */
  function onSseMessage(m: ChatMessage, raw: SseMessage) {
    // 从 m 反查所属会话；会话已被删除时不回退 activeSession，避免 sessionId 串台
    const sess = findSessionOf(m)
    if (sess && raw.id && !sess.serverSessionId) sess.serverSessionId = raw.id
    const msg = raw.message
    if (!msg) return
    const f = msg.features ?? {}
    switch (msg.type) {
      case 'progress':
        if (typeof f.progress === 'string' && f.progress) m.stages.push(f.progress)
        break
      case 'text_citations':
        for (const t of f.text_citations ?? []) m.content += t.text ?? ''
        break
      case 'doc_citations':
        m.citations = f.doc_citations ?? []
        break
      case 'statistics':
        m.statistics = {
          firstTokenRt: Number(f.first_token_rt ?? 0),
          tokensPerSec: Number(f.tokens_per_sec ?? 0),
          totalTokens: Number(f.total_tokens ?? 0),
          responseTime: Number(f.response_time ?? 0),
        }
        break
      case 'search_citations':
        // 辅助召回仅作展示预留，第一版不渲染
        break
      default:
        if (raw.status_code === 'ERROR') {
          m.status = 'error'
          m.error = '服务返回错误，请重试'
        }
    }
  }

  function finishAssistantMessage(m: ChatMessage) {
    if (m.status === 'streaming') m.status = 'done'
    streaming.value = false
    abortController = null
    touch(sessionOf(m))
    persist()
  }

  function failAssistantMessage(m: ChatMessage, e: unknown) {
    m.status = 'error'
    if (e instanceof ApiError || e instanceof StallError) m.error = e.userMessage
    else if ((e as Error)?.name === 'AbortError') {
      m.error = ''
      m.status = m.content ? 'done' : 'error'
      if (!m.content) m.error = '已停止生成'
    } else m.error = '网络异常，请检查连接后重试'
    streaming.value = false
    abortController = null
    touch(sessionOf(m))
    persist()
  }

  /** 发送一条提问并消费流式回答 */
  async function send(content: string) {
    const text = content.trim()
    if (!text || streaming.value) return
    appendUserMessage(text)
    const m = startAssistantMessage()
    abortController = new AbortController()
    try {
      await streamCompletion(
        {
          content: text,
          sessionId: activeSession.value?.serverSessionId,
          advancedConfig: DEFAULT_ADVANCED_CONFIG,
          signal: abortController.signal,
        },
        { onMessage: raw => onSseMessage(m, raw) },
      )
      finishAssistantMessage(m)
    } catch (e) {
      failAssistantMessage(m, e)
    }
  }

  /** 停止生成（中止当前流） */
  function stop() {
    abortController?.abort()
  }

  return {
    sessions,
    activeId,
    activeSession,
    streaming,
    createSession,
    deleteSession,
    renameSession,
    appendUserMessage,
    startAssistantMessage,
    onSseMessage,
    finishAssistantMessage,
    loadFromStorage,
    send,
    stop,
  }
})
```

- [ ] **Step 4: 运行测试确认通过**

```bash
cd web && pnpm test
```

预期：7 个用例 PASS。

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(store): 会话管理 + SSE 消息归一化 + localStorage 持久化"
```

---

### Task 8: 应用骨架（App 布局 + 路由 + 知识库页）

**Files:**
- Create: `web/src/router/index.ts`、`web/src/views/KbListView.vue`
- Modify: `web/src/App.vue`（整体替换）、`web/src/main.ts`（整体替换）

- [ ] **Step 1: 路由**

`web/src/router/index.ts`：

```ts
import { createRouter, createWebHistory } from 'vue-router'
import ChatView from '../views/ChatView.vue'
import KbListView from '../views/KbListView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/chat' },
    { path: '/chat', name: 'chat', component: ChatView },
    { path: '/kb', name: 'kb', component: KbListView },
  ],
})
```

- [ ] **Step 2: main.ts 接入 pinia + router**

`web/src/main.ts`（整体替换）：

```ts
import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { router } from './router'
import 'antdv-next/dist/reset.css'

createApp(App).use(createPinia()).use(router).mount('#app')
```

- [ ] **Step 3: App.vue 整体布局（顶栏 + 菜单 + router-view，ConfigProvider 中文）**

`web/src/App.vue`（整体替换）：

```vue
<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import zhCN from 'antdv-next/locale/zh_CN'
import { App as AApp, ConfigProvider, Layout, LayoutHeader, Menu } from 'antdv-next'

const route = useRoute()
const selectedKeys = computed(() => [route.path.startsWith('/kb') ? 'kb' : 'chat'])
</script>

<template>
  <ConfigProvider :locale="zhCN">
    <AApp>
      <Layout style="height: 100vh">
        <LayoutHeader style="display: flex; align-items: center; gap: 24px">
          <div class="logo">高教社智能问答</div>
          <Menu
            :selected-keys="selectedKeys"
            theme="dark"
            mode="horizontal"
            :items="[
              { key: 'chat', label: '智能问答' },
              { key: 'kb', label: '知识库' },
            ]"
            @click="({ key }: { key: string | number }) => $router.push(key === 'kb' ? '/kb' : '/chat')"
            style="flex: 1; min-width: 0"
          />
        </LayoutHeader>
        <router-view />
      </Layout>
    </AApp>
  </ConfigProvider>
</template>

<style scoped>
.logo {
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  white-space: nowrap;
}
</style>
```

- [ ] **Step 4: ChatView 占位（Task 9~10 实现正式版）**

`web/src/views/ChatView.vue`：

```vue
<template>
  <div style="padding: 24px">聊天页开发中…</div>
</template>
```

- [ ] **Step 5: 知识库列表页**

`web/src/views/KbListView.vue`：

```vue
<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { App as AApp, Table, Tag } from 'antdv-next'
import { fetchKbList } from '../api/kb'
import { ApiError } from '../api/errors'
import { kbTypeText } from '../config'
import type { KbItem } from '../api/types'

const { message } = AApp.useApp()

const loading = ref(false)
const list = ref<KbItem[]>([])
const pagination = reactive({ current: 1, pageSize: 10, total: 0 })

const columns = [
  { title: '名称', dataIndex: 'name', key: 'name' },
  { title: '编码', dataIndex: 'code', key: 'code', width: 140 },
  { title: '类型', dataIndex: 'kbType', key: 'kbType', width: 120 },
  { title: '描述', dataIndex: 'description', key: 'description', ellipsis: true },
  { title: '所属项目', dataIndex: 'projectCode', key: 'projectCode', width: 140 },
  { title: '状态', dataIndex: 'disableFlag', key: 'disableFlag', width: 90 },
  { title: '更新时间', dataIndex: 'updateTime', key: 'updateTime', width: 170 },
]

async function load() {
  loading.value = true
  try {
    const data = await fetchKbList(pagination.current, pagination.pageSize)
    list.value = data.list
    pagination.total = data.total
  } catch (e) {
    message.error(e instanceof ApiError ? e.userMessage : '知识库列表加载失败')
  } finally {
    loading.value = false
  }
}

function onTableChange(pag: { current?: number; pageSize?: number }) {
  pagination.current = pag.current ?? 1
  pagination.pageSize = pag.pageSize ?? 10
  load()
}

onMounted(load)
</script>

<template>
  <div style="padding: 24px; overflow: auto; flex: 1">
    <Table
      :columns="columns"
      :data-source="list"
      :loading="loading"
      :pagination="pagination"
      row-key="id"
      @change="onTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'kbType'">{{ kbTypeText(record.kbType) }}</template>
        <template v-else-if="column.key === 'disableFlag'">
          <Tag :color="record.disableFlag === 0 ? 'green' : 'red'">
            {{ record.disableFlag === 0 ? '启用' : '禁用' }}
          </Tag>
        </template>
        <template v-else-if="column.key === 'description'">
          {{ record.description || '—' }}
        </template>
        <template v-else-if="column.key === 'projectCode'">
          {{ record.projectCode || '—' }}
        </template>
      </template>
    </Table>
  </div>
</template>
```

- [ ] **Step 6: 启动验证**

```bash
cd web && pnpm dev
```

预期：页面显示顶栏「高教社智能问答」+ 菜单；切到「知识库」表格发起 `/api/kb/list` 请求（DevTools Network 可见，经代理）。若代理/鉴权正常则显示数据或后端业务错误提示；401/403 时 message 弹中文提示。

- [ ] **Step 7: 类型检查 + 测试全绿后 Commit**

```bash
cd web && pnpm exec vue-tsc --noEmit -p tsconfig.json && pnpm test
```

```bash
git add -A && git commit -m "feat: 应用骨架、路由与知识库列表页"
```

---

### Task 9: 聊天页子组件（输入框、会话侧栏、进度、引用卡片、气泡）

**Files:**
- Create: `web/src/components/ChatInput.vue`、`web/src/components/SessionSidebar.vue`、`web/src/components/ProgressStage.vue`、`web/src/components/CitationCard.vue`、`web/src/components/MessageBubble.vue`

- [ ] **Step 1: ChatInput.vue（Enter 发送 / Shift+Enter 换行 / 4000 字上限 / 流式时可停止）**

`web/src/components/ChatInput.vue`：

```vue
<script setup lang="ts">
import { ref } from 'vue'
import { Button, Textarea, Tooltip } from 'antdv-next'
import { SendOutlined, StopOutlined } from '@antdv-next/icons'
import { MAX_INPUT_LENGTH } from '../config'

const props = defineProps<{ streaming: boolean }>()
const emit = defineEmits<{ send: [text: string]; stop: [] }>()

const text = ref('')

function doSend() {
  const v = text.value.trim()
  if (!v || props.streaming) return
  emit('send', v)
  text.value = ''
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault()
    doSend()
  }
}
</script>

<template>
  <div class="chat-input">
    <Textarea
      v-model:value="text"
      :maxlength="MAX_INPUT_LENGTH"
      :auto-size="{ minRows: 1, maxRows: 8 }"
      placeholder="请输入问题，Enter 发送，Shift+Enter 换行"
      :disabled="streaming"
      @keydown="onKeydown"
    />
    <Tooltip :title="streaming ? '停止生成' : '发送'">
      <Button
        v-if="!streaming"
        type="primary"
        :icon="SendOutlined"
        :disabled="!text.trim()"
        @click="doSend"
      />
      <Button v-else danger :icon="StopOutlined" @click="emit('stop')" />
    </Tooltip>
    <span class="counter">{{ text.length }}/{{ MAX_INPUT_LENGTH }}</span>
  </div>
</template>

<style scoped>
.chat-input {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  padding: 12px 24px 16px;
  background: #fff;
  border-top: 1px solid #f0f0f0;
}
.chat-input :deep(textarea) {
  flex: 1;
}
.counter {
  font-size: 12px;
  color: #999;
  padding-bottom: 8px;
}
</style>
```

- [ ] **Step 2: SessionSidebar.vue（新建/切换/重命名/删除）**

`web/src/components/SessionSidebar.vue`：

```vue
<script setup lang="ts">
import { computed, ref } from 'vue'
import { Button, Dropdown, Empty, Input, Menu, Modal } from 'antdv-next'
import { DeleteOutlined, EditOutlined, MoreOutlined, PlusOutlined } from '@antdv-next/icons'
import { useChatStore } from '../stores/chat'

const store = useChatStore()
const renamingId = ref('')
const renameText = ref('')
const renameOpen = ref(false)

const items = computed(() =>
  store.sessions.map(s => ({ key: s.id, label: s.title })),
)

function openRename(id: string) {
  const s = store.sessions.find(x => x.id === id)
  if (!s) return
  renamingId.value = id
  renameText.value = s.title
  renameOpen.value = true
}

function confirmRename() {
  store.renameSession(renamingId.value, renameText.value)
  renameOpen.value = false
}

function confirmDelete(id: string) {
  Modal.confirm({
    title: '删除会话',
    content: '删除后不可恢复，确定删除该会话吗？',
    okText: '删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    onOk: () => store.deleteSession(id),
  })
}

function onMenuClick(key: string | number) {
  store.activeId = String(key)
}

const actionItems = [
  { key: 'rename', label: '重命名', icon: EditOutlined },
  { key: 'delete', label: '删除', icon: DeleteOutlined, danger: true },
]

function onAction(key: string, sessionId: string) {
  if (key === 'rename') openRename(sessionId)
  else if (key === 'delete') confirmDelete(sessionId)
}
</script>

<template>
  <div class="sidebar">
    <Button block :icon="PlusOutlined" style="margin: 12px 0" @click="store.createSession()">
      新建对话
    </Button>
    <Empty v-if="!store.sessions.length" description="暂无会话" />
    <Menu v-else :selected-keys="[store.activeId]" :items="items" @click="({ key }: any) => onMenuClick(key)">
      <template #itemRender="{ item }">
        <div class="session-item">
          <span class="title">{{ item.label }}</span>
          <Dropdown
            :menu="{ items: actionItems, onClick: ({ key }: any) => onAction(String(key), item.key) }"
            trigger="click"
          >
            <MoreOutlined class="more" @click.stop />
          </Dropdown>
        </div>
      </template>
    </Menu>
    <Modal v-model:open="renameOpen" title="重命名会话" ok-text="确定" cancel-text="取消" @ok="confirmRename">
      <Input v-model:value="renameText" :maxlength="20" show-count @press-enter="confirmRename" />
    </Modal>
  </div>
</template>

<style scoped>
.sidebar {
  width: 260px;
  padding: 0 12px;
  background: #fff;
  border-right: 1px solid #f0f0f0;
  overflow-y: auto;
}
.session-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.session-item .title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.more {
  visibility: hidden;
}
.session-item:hover .more {
  visibility: visible;
}
</style>
```

- [ ] **Step 3: ProgressStage.vue（折叠阶段步骤）**

`web/src/components/ProgressStage.vue`：

```vue
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { CheckCircleFilled, LoadingOutlined } from '@antdv-next/icons'

const props = defineProps<{ stages: string[]; streaming: boolean }>()
const expanded = ref(true)

// 流结束后自动收起
watch(
  () => props.streaming,
  v => {
    if (!v) expanded.value = false
  },
)

const current = computed(() => (props.streaming ? props.stages[props.stages.length - 1] : ''))
const doneCount = computed(() => (props.streaming ? props.stages.length - 1 : props.stages.length))
</script>

<template>
  <div v-if="stages.length" class="progress-stage" @click="expanded = !expanded">
    <div class="summary">
      <LoadingOutlined v-if="streaming" spin />
      <CheckCircleFilled v-else style="color: #52c41a" />
      <span v-if="streaming">{{ current || stages[stages.length - 1] }}</span>
      <span v-else>已完成 {{ doneCount }} 个检索阶段</span>
      <span class="toggle">{{ expanded ? '收起' : '展开' }}</span>
    </div>
    <ul v-if="expanded" class="stages">
      <li
        v-for="(s, i) in stages"
        :key="i"
        :class="{ current: streaming && i === stages.length - 1 }"
      >
        {{ s }}
      </li>
    </ul>
  </div>
</template>

<style scoped>
.progress-stage {
  cursor: pointer;
  user-select: none;
  background: #f7f9fc;
  border: 1px solid #eef1f6;
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 8px;
  font-size: 13px;
  color: #666;
}
.summary {
  display: flex;
  align-items: center;
  gap: 8px;
}
.toggle {
  margin-left: auto;
  color: #999;
  font-size: 12px;
}
.stages {
  margin: 8px 0 0;
  padding-left: 24px;
}
.stages li.current {
  color: #1677ff;
}
</style>
```

- [ ] **Step 4: CitationCard.vue（引用卡片：标题/页码/四级评分/摘要展开/坐标）**

`web/src/components/CitationCard.vue`：

```vue
<script setup lang="ts">
import { computed, ref } from 'vue'
import { Progress, Tag, Tooltip } from 'antdv-next'
import { DownOutlined, FileTextOutlined, UpOutlined } from '@antdv-next/icons'
import type { DocCitation } from '../api/types'

const props = defineProps<{ citation: DocCitation; index: number }>()
const expanded = ref(false)

const meta = computed(() => props.citation.metadata ?? {})
const title = computed(() => meta.value.file_title || meta.value.title || '未命名文档')
const score = computed(() => Math.round(Number(meta.value.score ?? 0)))
const scoreColor = computed(() => (score.value >= 80 ? '#52c41a' : score.value >= 60 ? '#faad14' : '#bfbfbf'))
const preview = computed(() => {
  const t = props.citation.page_content ?? ''
  return t.length > 120 ? `${t.slice(0, 120)}…` : t
})
const positions = computed(() => {
  const cp = meta.value.chunk_position
  if (!cp) return []
  return Array.isArray(cp) ? cp : [cp]
})
const scoreTip = computed(
  () =>
    `向量 ${fmt(meta.value.vec_score)} · 归一化 ${fmt(meta.value.normalized_score)} · 精排 ${fmt(meta.value.rerank_score)}`,
)
function fmt(v: unknown): string {
  return typeof v === 'number' ? v.toFixed(3) : '—'
}
</script>

<template>
  <div class="citation-card">
    <div class="head" @click="expanded = !expanded">
      <FileTextOutlined />
      <span class="title">[{{ index + 1 }}] {{ title }}</span>
      <Tag v-if="meta.pageIndex" color="blue">第 {{ meta.pageIndex }} 页</Tag>
      <Tooltip :title="scoreTip">
        <Progress
          :percent="score"
          :show-info="false"
          :stroke-color="scoreColor"
          size="small"
          style="width: 90px"
        />
      </Tooltip>
      <span class="score">{{ score }}</span>
      <component :is="expanded ? UpOutlined : DownOutlined" class="expand-icon" />
    </div>
    <div v-if="!expanded" class="preview">{{ preview }}</div>
    <template v-else>
      <div class="full">{{ citation.page_content }}</div>
      <div v-if="positions.length" class="positions">
        <div class="pos-title">定位信息</div>
        <div v-for="(p, i) in positions" :key="i" class="pos-item">
          第 {{ p.page }} 页 · {{ p.textType === 'line' ? '行' : '段落' }} ·
          [x {{ p.textBbox?.[0]?.toFixed(2) }}, y {{ p.textBbox?.[1]?.toFixed(2) }},
          w {{ p.textBbox?.[2]?.toFixed(2) }}, h {{ p.textBbox?.[3]?.toFixed(2) }}]
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.citation-card {
  border: 1px solid #eef1f6;
  border-radius: 8px;
  padding: 8px 12px;
  background: #fcfcfd;
  font-size: 13px;
}
.head {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}
.title {
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.score {
  color: #666;
  min-width: 24px;
  text-align: right;
}
.expand-icon {
  color: #999;
}
.preview,
.full {
  color: #666;
  margin-top: 6px;
  white-space: pre-wrap;
  word-break: break-word;
}
.positions {
  margin-top: 8px;
  border-top: 1px dashed #eee;
  padding-top: 6px;
  color: #999;
  font-size: 12px;
}
</style>
```

- [ ] **Step 5: MessageBubble.vue（用户右气泡 / AI 左结构：进度+正文+引用+统计+错误）**

`web/src/components/MessageBubble.vue`：

```vue
<script setup lang="ts">
import { computed } from 'vue'
import { Alert, Avatar, Button } from 'antdv-next'
import { RobotOutlined, UserOutlined } from '@antdv-next/icons'
import ProgressStage from './ProgressStage.vue'
import CitationCard from './CitationCard.vue'
import { renderMarkdown } from '../utils/markdown'
import type { ChatMessage } from '../stores/chat'

const props = defineProps<{ message: ChatMessage }>()
const emit = defineEmits<{ retry: [] }>()

const isUser = computed(() => props.message.role === 'user')
const html = computed(() => renderMarkdown(props.message.content))
const showEmptyHint = computed(
  () =>
    !isUser.value &&
    props.message.status === 'done' &&
    props.message.content &&
    props.message.citations.length === 0,
)
const statsLine = computed(() => {
  const s = props.message.statistics
  if (!s) return ''
  return `首 Token ${s.firstTokenRt}ms · ${s.tokensPerSec} tokens/s · 共 ${s.totalTokens} tokens · 总耗时 ${(s.responseTime / 1000).toFixed(1)}s`
})
</script>

<template>
  <div class="row" :class="{ user: isUser }">
    <Avatar v-if="!isUser" :icon="RobotOutlined" style="background: #1677ff; flex-shrink: 0" />
    <div class="bubble-wrap">
      <div class="bubble" :class="{ user: isUser }">
        <template v-if="isUser">{{ message.content }}</template>
        <template v-else>
          <ProgressStage :stages="message.stages" :streaming="message.status === 'streaming'" />
          <!-- eslint-disable-next-line vue/no-v-html -->
          <div v-if="html" class="markdown" v-html="html" />
          <div v-else-if="message.status === 'streaming'" class="pending">正在生成…</div>
          <div v-if="message.citations.length" class="citations">
            <div class="cit-title">参考来源（{{ message.citations.length }}）</div>
            <CitationCard
              v-for="(c, i) in message.citations"
              :key="i"
              :citation="c"
              :index="i"
            />
          </div>
          <div v-if="showEmptyHint" class="empty-hint">未检索到引用来源，可换个问法试试</div>
          <Alert
            v-if="message.status === 'error' && message.error"
            type="error"
            :message="message.error"
            show-icon
            style="margin-top: 8px"
          >
            <template #action>
              <Button size="small" @click="emit('retry')">重试</Button>
            </template>
          </Alert>
          <div v-if="statsLine" class="stats">{{ statsLine }}</div>
        </template>
      </div>
    </div>
    <Avatar v-if="isUser" :icon="UserOutlined" style="background: #87d068; flex-shrink: 0" />
  </div>
</template>

<style scoped>
.row {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;
}
.row.user {
  flex-direction: row;
  justify-content: flex-end;
}
.bubble-wrap {
  max-width: 78%;
}
.bubble {
  background: #f5f5f5;
  border-radius: 10px;
  padding: 12px 16px;
  line-height: 1.7;
  word-break: break-word;
}
.bubble.user {
  background: #e6f4ff;
  white-space: pre-wrap;
}
.citations {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.cit-title {
  font-size: 13px;
  color: #999;
}
.stats {
  margin-top: 8px;
  font-size: 12px;
  color: #bbb;
}
.empty-hint {
  margin-top: 8px;
  font-size: 12px;
  color: #faad14;
}
.pending {
  color: #999;
}

/* markdown 基础排版 */
.markdown :deep(p) {
  margin: 0 0 8px;
}
.markdown :deep(pre) {
  background: #0d1117;
  color: #e6edf3;
  padding: 12px;
  border-radius: 6px;
  overflow-x: auto;
}
.markdown :deep(code) {
  background: rgba(0, 0, 0, 0.06);
  border-radius: 4px;
  padding: 1px 5px;
}
.markdown :deep(pre code) {
  background: transparent;
  padding: 0;
}
.markdown :deep(ul),
.markdown :deep(ol) {
  padding-left: 22px;
  margin: 0 0 8px;
}
.markdown :deep(table) {
  border-collapse: collapse;
}
.markdown :deep(th),
.markdown :deep(td) {
  border: 1px solid #ddd;
  padding: 4px 10px;
}
</style>
```

- [ ] **Step 6: 类型检查通过并 Commit**

```bash
cd web && pnpm exec vue-tsc --noEmit -p tsconfig.json
```

预期：无错误。

```bash
git add -A && git commit -m "feat(components): 聊天页子组件（输入/侧栏/进度/引用/气泡）"
```

---

### Task 10: ChatView 正式版（串联 store 与子组件）

**Files:**
- Modify: `web/src/views/ChatView.vue`（整体替换占位）

- [ ] **Step 1: 实现 ChatView.vue（消息滚动到底、重试复用上一条问题）**

`web/src/views/ChatView.vue`（整体替换）：

```vue
<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import { Empty } from 'antdv-next'
import { useChatStore } from '../stores/chat'
import SessionSidebar from '../components/SessionSidebar.vue'
import MessageBubble from '../components/MessageBubble.vue'
import ChatInput from '../components/ChatInput.vue'

const store = useChatStore()
const listRef = ref<HTMLElement>()

onMounted(() => {
  store.loadFromStorage()
})

async function scrollToBottom() {
  await nextTick()
  if (listRef.value) listRef.value.scrollTop = listRef.value.scrollHeight
}

// 消息数量或最后一条内容变化时滚到底
watch(
  () => {
    const msgs = store.activeSession?.messages ?? []
    return [msgs.length, msgs.at(-1)?.content, msgs.at(-1)?.status]
  },
  scrollToBottom,
  { deep: false },
)

function onSend(text: string) {
  store.send(text)
}

function onRetry() {
  const msgs = store.activeSession?.messages ?? []
  const lastUser = [...msgs].reverse().find(m => m.role === 'user')
  if (lastUser) store.send(lastUser.content)
}
</script>

<template>
  <div class="chat-layout">
    <SessionSidebar />
    <div class="chat-main">
      <div ref="listRef" class="message-list">
        <Empty
          v-if="!store.activeSession?.messages.length"
          description="向高教社知识库提个问题吧"
          style="margin-top: 15vh"
        />
        <MessageBubble
          v-for="m in store.activeSession?.messages ?? []"
          :key="m.id"
          :message="m"
          @retry="onRetry"
        />
      </div>
      <ChatInput :streaming="store.streaming" @send="onSend" @stop="store.stop" />
    </div>
  </div>
</template>

<style scoped>
.chat-layout {
  display: flex;
  flex: 1;
  min-height: 0;
  background: #fff;
}
.chat-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
}
</style>
```

- [ ] **Step 2: 全量验证**

```bash
cd web && pnpm exec vue-tsc --noEmit -p tsconfig.json && pnpm test && pnpm build
```

预期：类型检查无错误；测试全 PASS；build 成功无报错。

- [ ] **Step 3: 联调实测（真接口）**

```bash
cd web && pnpm dev
```

手工检查清单：
- [ ] 输入问题（如「香料植物的功能综述有什么内容」）发送 → 观察进度词、打字机正文、引用卡片、统计行依次出现
- [ ] 同一会话再追问一句 → DevTools 里第二次请求带 `x-session-id` 头
- [ ] 流式中点「停止」→ 回答截断、状态正常
- [ ] 刷新页面 → 会话与消息从 localStorage 恢复
- [ ] 新建/重命名/删除会话正常
- [ ] 知识库页表格数据/分页正常（403 则说明 workspacecode≠appCode，在 `.env.local` 改 `SFM_WORKSPACE_CODE` 为正确值后重启 `pnpm dev` 再验）

- [ ] **Step 4: Commit**

```bash
git add -A && git commit -m "feat(chat): 聊天页正式版，流式问答联调通过"
```

---

## Self-Review 记录

- Spec §5.2 时序展示 → Task 7 `onSseMessage` + Task 9 `MessageBubble`/`ProgressStage` ✓
- Spec §5.3 引用卡片 → `CitationCard` ✓；§5.4 SSE 重连策略第一版降级为 429 单次重试 + 僵死报错（spec 已注明降级接受）✓
- Spec §5.5 默认 advanced_config → Task 3 单测锁定 ✓
- Spec §6 知识库分页 → Task 8 ✓（pageSize≤100）
- Spec §7 异常处理 → errors.ts + ApiError + failAssistantMessage + KbListView message ✓
- Spec §10 验证 → Task 10 Step 2/3 ✓
- 命名一致性：`streamCompletion`/`fetchKbList`/`resolveErrorMessage`/`kbTypeText`/`DocCitationFixture` 各任务引用一致 ✓
