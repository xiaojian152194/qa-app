# 高教社智能问答

面向 SFM（Smart Foundation Model）平台私有知识库的 RAG 智能问答 Web 应用。经典对话式流式问答 + 知识库列表浏览。

- 前端：Vue 3（`<script setup>` + TypeScript）+ [antdv-next](https://www.antdv-next.com) + Pinia + Vue Router + Vite
- 后端依赖：SFM 平台两个接口（知识库列表查询、向量库+ES 检索智能问答，SSE 流式）
- 本仓库仅前端，无后端登录认证；鉴权头由 Vite dev proxy 在 Node 侧注入，密钥不进浏览器产物

## 目录结构

```
web/
├── src/
│   ├── api/            # 类型定义、SSE 解析器、错误、kb/chat 接口封装
│   ├── config/         # 错误码映射、默认检索参数
│   ├── stores/         # 聊天会话状态（Pinia）
│   ├── utils/          # Markdown 渲染
│   ├── components/     # 输入框/会话侧栏/进度/引用卡片/气泡
│   ├── views/          # ChatView、KbListView
│   ├── router/         # 路由
│   ├── App.vue
│   └── main.ts
├── vite.config.ts      # 开发代理 + 鉴权头注入
└── package.json
```

## 快速开始

环境要求：Node.js ≥ 20，包管理器 pnpm。

```bash
cd web
pnpm install
```

### 配置凭据

复制模板并在 `web/.env.local` 填入真实值（该文件已被 `.gitignore` 排除，**不要提交**）：

```bash
cp web/.env.example web/.env.local
```

```dotenv
SFM_APP_KEY=<API Key，Bearer Token>
SFM_APP_CODE=<应用编码 appCode>
SFM_WORKSPACE_CODE=<工作空间编码，知识库列表接口必填>
```

> 鉴权头（`Authorization: Bearer …`、`appCode`、`x-sfm-workspacecode`）由 `vite.config.ts` 的 dev proxy 在 Node 侧注入，前端只请求同源相对路径 `/api/…`，密钥不会进入浏览器产物。

### 启动

```bash
cd web
pnpm dev
```

浏览器打开 <http://localhost:5173>。

- 顶部菜单「智能问答」→ 聊天页（流式回答、进度、引用、多轮对话）
- 顶部菜单「知识库」→ 知识库列表（服务端分页）

## 脚本

| 命令 | 说明 |
| --- | --- |
| `pnpm dev` | 启动开发服务器 |
| `pnpm build` | 类型检查 + 生产构建 |
| `pnpm test` | 运行 Vitest 单元测试 |

## 接口说明

| 前端请求 | 实际网关路径 |
| --- | --- |
| `/api/chat/...` | `/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/opentrek-chat/...` |
| `/api/kb/...` | `/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/kortex/api/kb/...` |

- 知识库列表：`POST /api/kb/list`，请求体 `{ "pageIndex": 1, "pageSize": 10 }`
- 智能问答：`POST /api/chat/v2/completions`，SSE 流式（`stream: true`），响应按 `message.type` 分派：`progress` / `text`（增量 token）/ `text_citations`（全文）/ `doc_citations`（引用）/ `statistics`（统计）

## 部署注意事项

- 本仓库的开发鉴权代理（`Authorization`/`appCode`/`x-sfm-workspacecode` 注入）仅用于本地开发；生产环境需由后端/网关层提供等价鉴权转发。
- 路由使用 HTML5 history 模式，生产部署需配置 SPA fallback（所有路径 rewrite 到 `index.html`）。
