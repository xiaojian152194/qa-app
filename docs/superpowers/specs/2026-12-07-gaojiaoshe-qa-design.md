# 高教社智能问答 — 设计文档

- 日期：2026-12-07
- 状态：已获用户确认
- 依据：`API_技术文档_v2.1.0.docx`（SFM 平台接口规范）、`llms-full.txt`（antdv-next 组件使用说明）

## 1. 目标与范围

面向内部使用的 RAG 智能问答 Web 应用，名称「高教社智能问答」。

**包含：**
- 经典对话式智能问答页（流式 SSE 回答、进度展示、引用卡片、多轮会话）
- 知识库列表页（分页表格，调用接口一）

**明确排除（YAGNI）：**
- 后端用户登录认证体系（本期不做）
- 知识库管理（增删改）、文档上传、权限体系
- PDF 溯源预览/坐标高亮（chunk_position 数据仅展示文本信息，不渲染 PDF 高亮）

## 2. 技术栈

| 层 | 选型 |
| --- | --- |
| 构建 | Vite |
| 框架 | Vue 3（Composition API，`<script setup>`，TypeScript） |
| UI | antdv-next（使用方式参照 llms-full.txt） |
| 状态 | Pinia |
| 路由 | Vue Router（`/chat` 默认、`/kb`） |
| UI 布局 | 经典对话式：顶栏 + 左侧会话列表 + 中间对话气泡 + 底部输入框 |

## 3. 工程结构

```
src/
├── api/
│   ├── types.ts        # 请求/响应/SSE 消息类型定义
│   ├── sseClient.ts    # fetch + ReadableStream SSE 解析器
│   ├── chat.ts         # RAG completions 调用封装
│   └── kb.ts           # kb/list 调用封装
├── stores/
│   ├── chat.ts         # 会话列表、消息、流式状态、sessionId 透传
│   └── kb.ts           # 知识库分页数据
├── views/
│   ├── ChatView.vue
│   └── KbListView.vue
├── components/
│   ├── SessionSidebar.vue
│   ├── MessageBubble.vue
│   ├── CitationCard.vue
│   ├── ProgressStage.vue
│   └── ChatInput.vue
├── router/index.ts
├── config/index.ts     # 错误码映射、默认 advanced_config
└── main.ts / App.vue
```

## 4. 鉴权与代理

- `.env.local`（加入 .gitignore）存放：
  - `SFM_APP_KEY=REDACTED_API_KEY`（Bearer Token）
  - `SFM_APP_CODE=REDACTED_APP_CODE`
  - `SFM_WORKSPACE_CODE`（接口一 kb/list 必填请求头，真实值需用户提供，未提供前知识库页无法联通）
- Vite dev server 配置 proxy：`/api` → `https://ai-yuliao.hep.com.cn`，在 `configure` 钩子中用 `proxyReq.setHeader` 注入 `Authorization: Bearer …`；`/api/chat` 前缀额外注入 `appCode` 头；`/api/kb` 前缀额外注入 `x-sfm-workspacecode` 头。
- 密钥不进入浏览器产物；前端代码只请求同源相对路径。
- 生产环境部署方式本期不处理（dev proxy 仅开发用）。

### 路径映射

| 前端请求 | 实际网关路径 |
| --- | --- |
| `/api/kb/...` | `/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/kortex/api/kb/...` |
| `/api/chat/...` | `/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/opentrek-chat/...` |

## 5. 聊天页设计

### 5.1 会话管理
- 会话列表存 localStorage（含会话标题、消息记录、sessionId、创建/更新时间）；支持新建、切换、重命名、删除。
- 首次提问后，从 SSE 外层 `id` 字段缓存 sessionId，后续请求透传 `x-session-id` 实现多轮上下文（当前接口仅支持单条 user 消息 + session 级服务端记忆）。

### 5.2 流式交互（核心）
消息按文档 §4.6 时序处理，渲染为 assistant 气泡内的三段结构：
1. **ProgressStage**：折叠步骤条，展示 progress 消息（检索知识词…多轮改写…检索召回…生成回答中…），当前阶段高亮，完成后收起
2. **正文**：拼接 `text_citations[].text` 增量打字机追加；**Markdown 渲染**（代码块、列表、加粗等，引入轻量 md 渲染器），防 XSS（不渲染原始 HTML）
3. **CitationCard 列表**：渲染 `doc_citations`（见 5.3）
4. 回答末尾展示 statistics 小字行：首 Token RT、tokens/s、total_tokens、总耗时

### 5.3 引用卡片（CitationCard）
- 标题：metadata.file_title + `第 N 页`（pageIndex）
- 综合分：score（0~100）进度条；展开显示 vec_score、normalized_score、rerank_score
- 摘要：page_content 截断展示，点击展开全文
- 展开区附 chunk_position（页码 + textBbox 比例坐标）文本信息

### 5.4 SSE 客户端（sseClient.ts）
- POST + fetch ReadableStream 按行解析 `data: {...}`（EventSource 不支持 POST/自定义头，不用）
- 按外层 `index` 去重；`finish=true` 主动关闭流
- 30s 无消息判定僵死 → 抛错提示（断点续传服务端未必支持，第一版重连即整轮重问的风险接受，重连逻辑退化为「报错 + 手动重试」）
- HTTP 429：读 `Retry-After`（或 `X-RateLimit-Retry-After`）等待后重试一次
- status_code=ERROR 或非 200：抛错给 UI 层展示

### 5.5 请求参数
固定单条 user message；`stream: true`；`advanced_config` 使用文档默认推荐值（embedding enable、top_k 30、threshold 0.52、rank top_k 3 等），第一版不暴露设置界面。

## 6. 知识库列表页

- a-table 分页表格：名称（name）、类型（kbType 映射 通用/项目/私有）、描述、状态（disableFlag 0 启用 / 1 禁用 标签）、更新时间、所属项目
- 服务端分页（pageIndex/pageSize，pageSize 上限 100），加载态与空态
- 请求头经代理注入 `x-sfm-workspacecode`

## 7. 异常处理

| 场景 | 处理 |
| --- | --- |
| 401 AUTH_FAILED | a-message 告警「API Key 失效」，聊天禁用输入 |
| 403 PERMISSION_DENIED | 提示 Key 与 appCode/workspacecode 不匹配 |
| 429 RATE_LIMIT | 按 Retry-After 退避，界面提示「请求过于频繁」 |
| 503 | 提示等待后重试；提供手动重试按钮 |
| 空召回 / 兜底回答 | 正常渲染服务端兜底文本，附「换个问法试试」提示 |
| 参数校验 | 输入框限 1~4000 字符，空内容禁发 |

## 8. 错误码映射

config 中维护 HTTP 状态码 + 业务错误码（PARAM_INVALID / AUTH_FAILED / PERMISSION_DENIED / RESOURCE_NOT_FOUND / RATE_LIMIT / INTERNAL_ERROR / GATEWAY_ERROR / SERVICE_UNAVAILABLE）到中文提示的映射表。

## 9. 限制与性能基线（实现时需遵守）

- 单次提问 prompt_tokens ≤ 8192；用户输入限 4000 字符
- top_k 上限：向量/ES 100，精排 20
- 流式并发建议 ≤ 30；单应用 QPS 50
- SSE 无心跳，依赖 TCP 保活

## 10. 验证方式

- `pnpm dev` 启动后手动验证：发起提问观察 SSE 各阶段渲染；`/kb` 分页与表格渲染
- 无自动化测试要求（如需要可在后续迭代补充）
