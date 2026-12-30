# 高教社智能问答平台

面向高教社语料库的 RAG 智能问答 Web 应用。经典对话式流式问答，支持学校统一认证登录、角色权限与管理员后台。

## 架构

```
浏览器（Vue 3 单页应用）
        │  HTTP :8999
        ▼
Spring Boot 2.7（Java 8，单进程）
  ├─ 静态资源：内嵌前端 dist（SPA history fallback）
  ├─ /api/**：JWT 鉴权 + 角色校验
  ├─ MySQL 8：用户、问答记录、登录记录
  └─ SFM 网关：SSE 问答（密钥仅在服务端）
```

- 前端：Vue 3（`<script setup>` + TypeScript）+ [antdv-next](https://www.antdv-next.com) + Pinia + Vue Router + Vite
- 后端：Spring Boot 2.7（Java 8），代理 SFM 平台 SSE 问答接口，MySQL 存储用户、问答与登录记录
- 部署：前端构建产物复制进后端 jar，单进程即单镜像；浏览器产物不含任何 SFM 密钥

## 快速开始（Docker Compose）

环境要求：Docker Engine 24+ / Docker Desktop（Compose v2）。镜像构建在**用户本机**完成，无需预装 Node.js、JDK 或 Maven。

```bash
cp .env.example .env
# 编辑 .env：至少替换 APP_JWT_SECRET（≥32 位随机串），填写 OAUTH_APP_SECRET 与 SFM_* 凭据
docker compose up -d --build
```

打开 <https://localhost:8999> 即可使用（测试环境使用内置自签证书，浏览器会提示证书不受信任，选择继续访问即可）。

- compose 项目名已固定为 `hep-qa`：仓库目录名含中文时，Compose 默认推导出的项目名会为空并报 `project name must not be empty`，显式指定后不受目录名影响。
- 首次构建会拉取 Node / Maven / JDK 基础镜像并下载依赖，耗时数分钟。
- 全部用户只能通过学校统一认证（CAS OAuth2.0）登录；首次登录自动创建平台账号。
- 管理员白名单由 `OAUTH_ADMIN_IDS` 配置，默认 **T241801003** 首次登录即为管理员。
- `APP_JWT_SECRET` 未设置时 compose 会直接报错退出，避免默认密钥被带上线。
- 生产环境请在**首次启动前**修改 `.env` 中的 `MYSQL_ROOT_PASSWORD`、`DB_PASSWORD`、`APP_JWT_SECRET`、`OAUTH_APP_SECRET`，并确认 `OAUTH_CALLBACK_URL`、`OAUTH_ADMIN_IDS` 正确。

常用运维命令：

```bash
docker compose ps                 # 查看容器状态
docker compose logs -f app        # 查看应用日志
docker compose down               # 停止并删除容器（保留数据卷）
docker compose down -v            # 停止并删除容器与 MySQL 数据卷（清空数据）
```

MySQL 数据保存在 compose 命名卷 `mysql_data`（因项目名固定为 `hep-qa`，实际 Docker 卷名为 `hep-qa_mysql_data`），容器重建不丢数据；健康检查通过（`mysqladmin ping`）后 app 才会启动，首次启动由 `schema.sql` 自动建表并初始化角色与管理员。

镜像由根目录 `Dockerfile` 三阶段构建：

1. `node:20-alpine` 构建前端（`pnpm build`）；
2. `maven:3.9-eclipse-temurin-8` 把前端 `dist/` 复制进 `server/src/main/resources/static/` 并打包 fat jar；
3. `eclipse-temurin:8-jre` 仅复制 jar 运行，`EXPOSE 8999`。

## 本地开发

环境要求：Node.js ≥ 20、pnpm、JDK 8、Maven 3.9+、MySQL 8（或 Docker）。

```bash
# 0. 可选：用 compose 只启动 MySQL（先准备 .env，compose 会校验 APP_JWT_SECRET 必填）
cp .env.example .env
docker compose up -d mysql

# 1. 后端 8999（默认连 localhost:3306/hep_qa，账号 hep_qa/hep_qa）
cd server
mvn spring-boot:run

# 2. 前端 5173（Vite 把 /api 代理到 http://localhost:8999）
cd web
pnpm install
pnpm dev
```

浏览器打开 <http://localhost:5173>。开发态需要同时启动后端（8999）与 `pnpm dev`；登录、问答等接口全部由后端处理。

也可以把前端产物并入 jar，单进程运行：

```bash
cd web
pnpm build:server        # vite build + 复制 dist/ 到 server/src/main/resources/static/
cd ../server
mvn -DskipTests package
java -jar target/qa-server-1.0.0.jar
```

然后访问 <https://localhost:8999>（使用 `SERVER_SSL_ENABLED=true` 时）；未启用 SSL 的本地开发仍为 HTTP。

## 环境变量

后端通过环境变量注入配置（默认值见 `server/src/main/resources/application.yml`）：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `APP_JWT_SECRET` | 无（compose 必填） | JWT 签名密钥，生产环境必须设置为 ≥32 位随机串 |
| `APP_JWT_EXPIRE_HOURS` | `8` | 登录 token 有效期（小时） |
| `SERVER_SSL_ENABLED` | Docker compose 为 `true`，应用默认 `false` | 是否启用 HTTPS |
| `SERVER_SSL_KEY_STORE` | Docker 默认 `/app/server.p12` | PKCS12 证书路径 |
| `SERVER_SSL_KEY_STORE_PASSWORD` | `changeit` | 证书库密码 |
| `SERVER_SSL_KEY_ALIAS` | `server` | 证书别名 |
| `DB_HOST` | `localhost` | MySQL 主机（compose 内为 `mysql`） |
| `DB_PORT` | `3306` | MySQL 端口 |
| `DB_NAME` | `hep_qa` | 数据库名 |
| `DB_USER` | `hep_qa` | 数据库用户 |
| `DB_PASSWORD` | `hep_qa` | 数据库密码 |
| `APP_LOCAL_LOGIN_ENABLED` | `false` | 是否允许本地账号密码登录；全部用户统一认证时保持 `false` |
| `OAUTH_APP_ID` | `2134840977560731650` | 统一认证应用 APP ID |
| `OAUTH_APP_SECRET` | 无 | 统一认证应用密钥，必须通过环境变量配置 |
| `OAUTH_CALLBACK_URL` | `https://117.73.22.90:8999/api/auth/oauth/callback` | 统一认证回调地址，需与统一认证平台配置一致 |
| `OAUTH_ADMIN_IDS` | `T241801003` | 管理员白名单（统一认证学/工号，逗号分隔），白名单账号登录自动成为管理员 |
| `APP_INIT_ADMIN_USERNAME` | `admin@inspur.com` | 仅初始化数据库管理员记录（本地密码登录已关闭） |
| `APP_INIT_ADMIN_PASSWORD` | `inspur@inspur.com` | 同上，仅用于初始记录 |
| `SFM_BASE_URL` | `https://ai-yuliao.hep.com.cn` | SFM 网关地址 |
| `SFM_APP_KEY` | 空 | SFM API Key（Bearer Token） |
| `SFM_APP_CODE` | 空 | SFM 应用编码 appCode |
| `SFM_WORKSPACE_CODE` | 空 | SFM 工作空间编码（后端知识库代理接口使用，前端已不展示知识库） |
| `APP_CHAT_CONCURRENCY` | `8` | 问答并发上限 |
| `APP_CHAT_READ_TIMEOUT_SECONDS` | `30` | 问答读取超时（秒） |

- SFM 凭据**只存在于后端进程**；前端只请求同源相对路径 `/api/…` 并携带登录 JWT，浏览器产物中不含任何密钥。
- 前端不读取 SFM 环境变量，本地开发无需 `web/.env.local`。
- `.env` 含真实密钥，已被 `.gitignore` 忽略；仓库只提交占位模板 `.env.example`。
- `MYSQL_ROOT_PASSWORD` 仅用于 compose 中 MySQL 容器的 root 密码，不会传给应用容器。

## 权限说明

| 功能 | 普通用户（`user`） | 管理员（`admin`） |
| --- | --- | --- |
| 智能问答（流式回答、多轮会话、引用） | ✅ | ✅ |
| 问答记录 | ❌ | ✅ |
| 登录记录 | ❌ | ✅ |
| 用户管理（新增/编辑/禁用/删除/重置密码） | ❌ | ✅ |

- 全部用户只能通过统一认证登录，本地账号密码登录默认关闭（`APP_LOCAL_LOGIN_ENABLED=false`）。
- 首次统一认证登录会自动创建本地用户并默认赋予普通用户角色；`OAUTH_ADMIN_IDS` 中的账号登录后自动成为管理员。
- 已有本地用户按统一认证学/工号或已绑定外部身份匹配，禁用状态继续生效。
- 登录态保存在**会话 Cookie**（无过期时间）：同一浏览器的多个标签页共享登录态（新标签页免登录），**关闭浏览器后自动失效、需重新登录**；聊天历史按用户单独保存在本地，重新登录后仍可查看自己的历史。
- 后端每次请求都按数据库中的最新角色与状态校验，禁用、降级即时生效；重置密码后该用户需重新登录，但已签发的旧 token 在有效期内（默认 8 小时）仍可用，如需立即失效请调低 `APP_JWT_EXPIRE_HOURS` 或后续引入 token 版本号。

## 目录结构

```
Dockerfile                 # 三阶段构建：前端 → 后端 jar → 运行镜像
docker-compose.yml         # MySQL 8 + 应用（含健康检查与数据卷）
.env.example               # 环境变量模板（复制为 .env 后填写）
.dockerignore              # 构建上下文排除项（保留 web/public/login.mp4）
web/
├── src/
│   ├── api/            # 类型定义、SSE 解析器、错误、http 封装与各接口
│   ├── config/         # 错误码映射、默认检索参数
│   ├── stores/         # 登录态与聊天会话状态（Pinia）
│   ├── utils/          # Markdown 渲染
│   ├── components/     # 输入框/会话侧栏/进度/引用卡片/气泡
│   ├── views/          # 聊天、用户管理、问答/登录记录、登录页
│   ├── router/         # 路由与登录/角色守卫
│   ├── App.vue
│   └── main.ts
├── scripts/
│   └── copy-dist.mjs   # 把 dist/ 复制到后端 static/
├── vite.config.ts      # 开发代理 /api → http://localhost:8999
└── package.json
server/
├── src/main/java/com/hep/qa/   # 鉴权、用户/记录管理、SFM 代理
├── src/main/resources/         # application.yml、schema.sql
└── pom.xml
```

## 脚本

| 命令 | 说明 |
| --- | --- |
| `pnpm dev` | 启动开发服务器（需后端 8999） |
| `pnpm build` | 类型检查 + 生产构建（仅前端 `dist/`） |
| `pnpm build:server` | 生产构建并复制产物到后端静态目录，供打包 jar |
| `pnpm test` | 运行 Vitest 单元测试 |

## 接口说明

| 前端请求 | 后端行为 |
| --- | --- |
| `/api/chat/completions` | 校验登录态后代理 SFM 问答接口，SSE 流式透传并落库 |
| `/api/chat/history` | 当前登录用户自己的问答历史（跨设备同步，普通用户可访问） |
| `/api/chat/history/deleted` | 当前用户已软删除的会话 id（用于其他设备清理本地历史缓存） |
| `/api/chat/history/{conversationId}`（DELETE） | 用户删除自己的历史会话（软删除并记录删除人/时间，普通用户可访问） |
| `/api/chat/history/batch-delete`（POST `{conversationIds}`） | 用户批量删除自己的历史会话（软删除，单次 ≤500 个） |
| `/api/auth/*`、`/api/users`、`/api/qa-records`、`/api/login-records` | 后端本地接口（JWT + 角色校验） |
| `/api/auth/oauth/authorize` | 跳转学校统一认证授权（生成 state） |
| `/api/auth/oauth/callback` | 统一认证回调：code 换 token、拉取用户信息、自动建号并签发 JWT |
| `/api/health` | 健康检查，返回 `{"success":true,"data":{"status":"UP"}}` |

- 智能问答：`POST /api/chat/completions`，请求体 `{ "messages": [{ "role": "user", "content": "…" }], "stream": true, "advanced_config": { … } }`，多轮会话通过 `x-session-id` 头透传；响应为 SSE（`stream: true`），按 `message.type` 分派：`progress` / `text`（增量 token）/ `text_citations`（全文）/ `doc_citations`（引用）/ `statistics`（统计）
- 引用结构：真实接口的 `doc_citations` 为 `[{ "query", "documents": [ { metadata, page_content, type } ] }]` 包装结构，标题取 `metadata.file_title`（回退 `metadata.doc_ref.title` / `metadata.name`），页码取 `metadata.doc_ref.pageIndex`，前端已做归一化处理
- 记录查询：`/api/qa-records`、`/api/login-records` 支持 `user`（账号或姓名模糊匹配）、`keyword`（问答内容）、`success`（登录结果）、`from`/`to`（时间范围）过滤，`page`/`size` 分页
- 管理员问答记录页为只读，不提供删除入口；用户删除会话采用软删除，记录保留并在管理端展示 `deleted`、`deletedByUsername`、`deletedAt`，管理员可按 `deleted=true/false` 筛选。
- 统一认证字段映射：`id`/`CODE` → 学/工号（本地登录账号和外部标识），`XM` → 姓名；`ZJHM`、CA 证书等敏感属性不落库；`access_token` 仅用于拉取用户信息后丢弃，系统只签发自己的 JWT。

## 构建缓存说明

- Docker 构建已做分层缓存：`server/src` 未变化时，后端 Maven 编译打包层直接命中缓存，不会重新编译；只有前端变化时，仅重新构建前端并执行一步轻量的 `jar uf` 把静态资源注入 jar。
- 首次构建或修改后端代码后才会重新编译后端；如需强制全量重建：`docker compose build --no-cache`。
- 后端构建使用 `server/settings.xml` 中的阿里云 Maven 镜像，避免国内直连 Central 过慢导致长时间无输出。

## 部署注意事项

- 生产环境直接部署内嵌前端产物的 fat jar，SFM 凭据只放在后端环境变量中，不进入浏览器产物。
- 路由使用 HTML5 history 模式，后端已配置 SPA fallback（所有前端路径 forward 到 `index.html`）。
- 更新前端后重建镜像即可：`docker compose up -d --build`；如直接部署 jar，则先 `pnpm build:server` 再 `mvn -DskipTests package`。
- `web/dist/`、`server/src/main/resources/static/`、`server/target/`、`.env` 均为构建/本地文件，已被 `.gitignore` 忽略，不要提交。
- 数据备份请备份 MySQL 数据卷：`docker run --rm -v hep-qa_mysql_data:/data -v <宿主机备份目录>:/backup alpine tar czf /backup/mysql-data.tar.gz -C /data .`；删除卷会清空所有用户与记录。
- 服务健康检查：`GET https://localhost:8999/api/health`（HTTPS 部署时使用 `curl -k` 忽略自签证书提示）。
- **HTTPS 证书**：测试镜像内置自签证书（CN/SAN=`117.73.22.90`，同时含 `localhost`），`docker compose` 默认以 HTTPS 启动。正式部署时把学校提供的证书转换为 PKCS12 并挂载覆盖，例如：
  ```bash
  openssl pkcs12 -export -in server.crt -inkey server.key -out server.p12 -name server -passout pass:你的密码
  ```
  然后在 `docker-compose.yml` 中挂载证书并设置 `SERVER_SSL_KEY_STORE`、`SERVER_SSL_KEY_STORE_PASSWORD`、`SERVER_SSL_KEY_ALIAS`，同步把 `OAUTH_CALLBACK_URL` 改为正式 HTTPS 域名，并在统一认证平台更新回调地址。

## 已知限制

- 当前开发机未安装 Docker，`Dockerfile` 与 `docker-compose.yml` **未在本机实际构建验证**；首次部署请在装有 Docker 的环境执行 `docker compose up -d --build`，并用 `docker compose logs -f app` 确认启动成功。
- 运行镜像以 root 用户启动（简化配置），对安全要求更高的环境可自行改为非 root 用户。
- 单实例部署：问答并发由 `APP_CHAT_CONCURRENCY` 限制，横向扩容需要额外处理会话与数据库连接。
