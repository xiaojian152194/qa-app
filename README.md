# 高教社智能问答

面向高教社语料库的 RAG 智能问答 Web 应用。经典对话式流式问答 + 知识库列表浏览，支持 JWT 登录与角色权限。

- 前端：Vue 3（`<script setup>` + TypeScript）+ [antdv-next](https://www.antdv-next.com) + Pinia + Vue Router + Vite
- 后端：Spring Boot 2.7（Java 8），代理 SFM 平台知识库列表与 SSE 问答接口，MySQL 存储用户、问答与登录记录
- 部署：前端构建产物复制进后端 jar，单进程即单镜像，浏览器产物不含任何 SFM 密钥

## 目录结构

```
web/
├── src/
│   ├── api/            # 类型定义、SSE 解析器、错误、http 封装与各接口
│   ├── config/         # 错误码映射、默认检索参数
│   ├── stores/         # 登录态与聊天会话状态（Pinia）
│   ├── utils/          # Markdown 渲染
│   ├── components/     # 输入框/会话侧栏/进度/引用卡片/气泡
│   ├── views/          # 聊天、知识库、用户管理、问答/登录记录、登录页
│   ├── router/         # 路由与登录/角色守卫
│   ├── App.vue
│   └── main.ts
├── scripts/
│   └── copy-dist.mjs   # 把 dist/ 复制到后端 static/
├── vite.config.ts      # 开发代理 /api → http://localhost:8080
└── package.json
server/
├── src/main/java/com/hep/qa/   # 鉴权、用户/记录管理、SFM 代理
├── src/main/resources/         # application.yml、schema.sql
└── pom.xml
```

## 快速开始

环境要求：Node.js ≥ 20、pnpm、JDK 8、Maven 3.9+、MySQL 8。

```bash
cd web
pnpm install
```

### 配置

SFM 凭据只存在于后端进程，通过环境变量注入（默认值见 `server/src/main/resources/application.yml`）：

```dotenv
# 数据库
DB_HOST=localhost
DB_PORT=3306
DB_NAME=hep_qa
DB_USER=hep_qa
DB_PASSWORD=hep_qa
# SFM 平台
SFM_BASE_URL=https://ai-yuliao.hep.com.cn
SFM_APP_KEY=<API Key，Bearer Token>
SFM_APP_CODE=<应用编码 appCode>
SFM_WORKSPACE_CODE=<工作空间编码，知识库列表接口必填>
# JWT 与初始管理员（生产环境务必修改）
APP_JWT_SECRET=<至少 32 位随机串>
APP_INIT_ADMIN_USERNAME=admin@inspur.com
APP_INIT_ADMIN_PASSWORD=inspur@inspur.com
```

> 前端只请求同源相对路径 `/api/…` 并携带登录 JWT，不含任何 SFM 密钥；真实密钥由后端代理在服务端注入。

### 开发态启动

前后端分别启动：

```bash
# 终端 1：后端 8080
cd server
mvn spring-boot:run

# 终端 2：前端 5173（Vite 把 /api 代理到 http://localhost:8080）
cd web
pnpm dev
```

浏览器打开 <http://localhost:5173>。开发态需要同时启动后端(8080) 与 `pnpm dev`；登录、问答、知识库等接口全部由后端处理。

- 顶部菜单「智能问答」→ 聊天页（流式回答、进度、引用、多轮对话）
- 顶部菜单「知识库」→ 知识库列表（服务端分页，仅管理员）
- 管理员另有「问答记录」「登录记录」「用户管理」页面

## 单镜像构建

前端产物打进后端 jar，最终只需部署一个 jar：

```powershell
cd web
pnpm build:server        # vite build + 复制 dist/ 到 server/src/main/resources/static/
cd ..\server
mvn -q -DskipTests package
```

产物形态：`server/target/qa-server-1.0.0.jar` 内嵌前端静态资源

- `BOOT-INF/classes/static/index.html`
- `BOOT-INF/classes/static/login.mp4`
- `BOOT-INF/classes/static/assets/*.js|*.css`

运行 `java -jar target/qa-server-1.0.0.jar` 即可由同一进程提供页面与 `/api`，无需单独的 Nginx/静态服务器。SPA history 路由由后端 fallback 到 `index.html`。

> `server/src/main/resources/static/` 是 `pnpm build:server` 生成的构建产物，已被 `.gitignore` 忽略，不要提交。

## 脚本

| 命令 | 说明 |
| --- | --- |
| `pnpm dev` | 启动开发服务器（需后端 8080） |
| `pnpm build` | 类型检查 + 生产构建（仅前端 `dist/`） |
| `pnpm build:server` | 生产构建并复制产物到后端静态目录，供打包 jar |
| `pnpm test` | 运行 Vitest 单元测试 |

## 接口说明

| 前端请求 | 后端行为 |
| --- | --- |
| `/api/chat/completions` | 校验登录态后代理 SFM 问答接口，SSE 流式透传并落库 |
| `/api/kb/list` | 代理 SFM 知识库列表接口（仅管理员） |
| `/api/auth/*`、`/api/users`、`/api/qa-records`、`/api/login-records` | 后端本地接口（JWT + 角色校验） |

- 知识库列表：`POST /api/kb/list`，请求体 `{ "pageIndex": 1, "pageSize": 10 }`
- 智能问答：`POST /api/chat/completions`，请求体 `{ "messages": [{ "role": "user", "content": "…" }], "stream": true, "advanced_config": { … } }`，多轮会话通过 `x-session-id` 头透传；响应为 SSE（`stream: true`），按 `message.type` 分派：`progress` / `text`（增量 token）/ `text_citations`（全文）/ `doc_citations`（引用）/ `statistics`（统计）

## 部署注意事项

- 生产环境直接部署内嵌前端产物的 fat jar，SFM 凭据只放在后端环境变量中，不进入浏览器产物。
- 路由使用 HTML5 history 模式，后端已配置 SPA fallback（所有前端路径 forward 到 `index.html`）。
- 更新前端后需重新执行 `pnpm build:server` 再打包，确保 jar 内静态资源是最新构建。
