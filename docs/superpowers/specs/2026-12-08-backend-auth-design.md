# 高教社智能问答 — 后端与鉴权体系 设计文档（v2）

- 日期：2026-12-08
- 状态：待用户确认（已确认核心决策：JWT、单镜像、初始管理员）
- 依据：v1 设计（`2026-12-07-gaojiaoshe-qa-design.md`）、SFM 接口文档、用户新增需求

## 1. 背景与目标

现有项目为纯前端 Vue3 + antdv-next，直接经 Vite dev proxy 调 SFM 网关。现新增：

1. **后端服务**：Java 1.8 + Spring Boot 2.7.18，提供登录、用户管理、记录查询、SFM 代理。
2. **用户体系**：仅管理员可创建账号（不开放注册）；首次登录强制改密。
3. **权限**：`admin` / `user` 两级；普通用户仅「知识问答」，管理员可看「知识库列表」「问答记录」「登录记录」「用户管理」。
4. **数据落库**：问答内容（问题/答案/引用/token/耗时/状态/会话）与登录记录写入 MySQL。
5. **登录页**：左视频背景（`login.mp4` 循环静音播放）+ 右登录表单，仿参考图。
6. **部署**：单 Docker 镜像（Spring Boot 托管前端静态资源 + API）+ docker-compose（MySQL）。

**明确不做**：自助注册、找回密码、多租户、审计日志之外的复杂权限（菜单级/按钮级权限不做，仅角色级）。

## 2. 总体架构

```
浏览器
  │  /            → Spring Boot 静态资源（web/dist，history fallback）
  │  /api/**      → Spring Boot REST API（JWT 鉴权）
  │  /api/chat/*  → 后端代理 SFM SSE（注入 Authorization/appCode）→ 累积答案 → 落库
  │  /api/kb/*    → 后端代理 SFM 知识库列表（注入 Authorization + x-sfm-workspacecode）
  ▼
Spring Boot 2.7.18 (Java 8)
  ├─ MySQL 8：sys_user / sys_role / sys_user_role / login_record / qa_record
  └─ SFM 网关 https://ai-yuliao.hep.com.cn
```

- 开发态：Vite dev server 代理 `/api` → `http://localhost:8080`（后端），后端再代理 SFM。
- 生产态：单个 Spring Boot 进程，同源无 CORS。
- 密钥只存在于后端（application.yml / 环境变量），前端不再接触 SFM 密钥。

## 3. 数据模型（MySQL 8, utf8mb4）

```sql
sys_user(
  id BIGINT PK AI,
  username VARCHAR(64) UNIQUE NOT NULL,     -- 登录名，邮箱格式
  display_name VARCHAR(64) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,      -- BCrypt
  role_code VARCHAR(32) NOT NULL DEFAULT 'user',  -- admin / user
  status TINYINT NOT NULL DEFAULT 1,        -- 1 启用 / 0 禁用
  must_change_password TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  last_login_at DATETIME NULL
)

sys_role(id BIGINT PK AI, code VARCHAR(32) UNIQUE, name VARCHAR(64), description VARCHAR(255))
sys_user_role(user_id BIGINT, role_id BIGINT, PK(user_id, role_id))

login_record(
  id BIGINT PK AI, user_id BIGINT NULL, username VARCHAR(64) NOT NULL,
  success TINYINT NOT NULL, ip VARCHAR(64), user_agent VARCHAR(255),
  message VARCHAR(255), login_at DATETIME NOT NULL
)

qa_record(
  id BIGINT PK AI, user_id BIGINT NOT NULL, username VARCHAR(64) NOT NULL,
  session_id VARCHAR(64) NULL,              -- 前端会话 UUID（本地会话）
  server_session_id VARCHAR(64) NULL,       -- SFM 返回的 x-session-id
  question TEXT NOT NULL, answer MEDIUMTEXT,
  citations_json MEDIUMTEXT,                -- doc_citations 原样 JSON
  model VARCHAR(64), prompt_tokens INT, completion_tokens INT, total_tokens INT,
  first_token_rt INT, tokens_per_sec DECIMAL(10,2), cost_ms INT,
  status VARCHAR(16) NOT NULL,              -- success / error / stopped
  error_msg VARCHAR(500),
  created_at DATETIME NOT NULL, finished_at DATETIME NULL,
  INDEX idx_user_time (user_id, created_at), INDEX idx_time (created_at)
)
```

初始化：`schema.sql` 建表 + `data.sql` 写入 `sys_role`（admin/user）与初始管理员
（`admin@inspur.com`，BCrypt(`inspur@inspur.com`)，role=admin，`must_change_password=1`）。
管理员账号/密码/是否强制改密可由环境变量覆盖（`APP_INIT_ADMIN_USERNAME/PASSWORD`）。

## 4. 鉴权与权限

- 登录：`POST /api/auth/login {username, password}` → 校验 BCrypt → 写 `login_record` → 签发 JWT。
  - 成功返回 `{ token, user: { id, username, displayName, role, mustChangePassword } }`
  - 失败统一返回 `401 { success:false, errorMsg:"用户名或密码错误" }`，并记录失败登录（含 IP、UA）。
- JWT：HS256，`jjwt 0.9.1`；payload 含 `uid/username/role`，有效期 8h（可配 `APP_JWT_EXPIRE_HOURS`）。
- 请求头 `Authorization: Bearer <token>`；拦截器校验并注入 `UserContext`（ThreadLocal）。
- 强制改密：`must_change_password=1` 时，除 `POST /api/auth/change-password`、`GET /api/auth/me`、`POST /api/auth/logout` 外的所有接口返回 `403 { errorMsg:"请先修改初始密码" }`；前端登录后跳转强制改密页（不可跳过）。
- 角色校验：`@RequireRole("admin")` 注解 + 拦截器；普通用户访问管理接口返回 403。
- 状态：`status=0` 禁用用户登录直接拒绝并记录失败登录。

## 5. 接口清单

### 认证
| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/auth/login` | 公开 | 登录，返回 token |
| POST | `/api/auth/logout` | 登录 | 登出（前端丢弃 token；后端仅记录） |
| GET | `/api/auth/me` | 登录 | 当前用户信息 |
| POST | `/api/auth/change-password` | 登录 | `{oldPassword,newPassword}`，成功后清除 must_change_password |

### 用户管理（admin）
| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/users?page&size&keyword` | 分页列表（不含密码） |
| POST | `/api/users` | `{username,displayName,password,role}` 新建 |
| PUT | `/api/users/{id}` | `{displayName,role,status}` 修改 |
| DELETE | `/api/users/{id}` | 删除（不能删自己/不能删最后一个 admin） |
| POST | `/api/users/{id}/reset-password` | `{newPassword}`，并置 must_change_password=1 |

### 记录查询（admin）
| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/qa-records?page&size&userId&keyword&from&to` | 问答记录分页（时间倒序） |
| GET | `/api/qa-records/{id}` | 单条详情（含引用 JSON） |
| GET | `/api/login-records?page&size&userId&success&from&to` | 登录记录分页 |

### 业务代理
| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/chat/completions` | 登录 | 透传 SFM SSE；后端注入鉴权头；累积答案落库 `qa_record` |
| POST | `/api/kb/list` | admin | 透传 SFM 知识库列表 |

统一响应：`{ success: boolean, errorMsg: string, data: ... }`；HTTP 状态码语义同 SFM（401/403/404/400/500）。

## 6. 问答代理与落库流程

```
前端 POST /api/chat/completions (SSE)
  → 后端创建 qa_record（status=pending, question, user, session_id）
  → 用 HttpURLConnection 连接 SFM /opentrek-chat/v2/completions
  → 读取 SSE：逐条追加写回前端 SseEmitter；解析 text 增量累积 answer；
    doc_citations 存 citations_json；statistics 存 token/耗时；记录 server_session_id
  → 客户端断开/超时：status=stopped，answer 为已累积内容
  → 结束：status=success，写 finished_at、cost_ms，UPDATE 记录
  → 异常：status=error，error_msg 截断 500 字
```

- SSE 写回使用 `SseEmitter`（Servlet 容器异步），每收到一条 `data:` 行即 `emitter.send()`；
  对前端保持与 SFM 相同的 `data: {...}` 帧格式，前端解析逻辑不变。
- 问答记录写入是「先 insert 拿 id，再流式增量 update」。

## 7. 前端改造

- 新增页面：`LoginView.vue`（视频背景 + 表单）、`ForcePasswordView.vue`（首登强制改密）、
  `UsersView.vue`（用户管理）、`QaRecordsView.vue`（问答记录）、`LoginRecordsView.vue`（登录记录）。
- 新增 `stores/auth.ts`：token/user 持久化（localStorage）；`api/http.ts` 统一 fetch 封装：
  自动加 `Authorization`，401 清 token 跳登录，错误统一 toast。
- 路由守卫：
  - 无 token → `/login`
  - `mustChangePassword` → 仅允许 `/force-password`
  - `/kb`、`/users`、`/qa-records`、`/login-records` 仅 admin
- 菜单：普通用户仅「智能问答」；admin 显示「智能问答 / 知识库 / 问答记录 / 登录记录 / 用户管理」。
- 聊天与知识库请求改走 `/api/chat/completions`、`/api/kb/list`（不再直连 SFM，前端不持有密钥）。
- 登录页布局（仿参考图）：
  - 左 ~62%：`login.mp4` 全屏 `object-fit: cover`，`muted autoplay loop playsinline`，暗色遮罩
  - 右 ~38% 白底：标题「欢迎登录」+「高教社语料库与 Lovong 创新应用平台」、登录名/密码输入、
    「登录」按钮（主色 `#5b5bd6`）、错误提示；移动端上下堆叠
- 视频：`web/public/login.mp4`（来源 `C:\Users\XiaoYu\Desktop\login.mp4`）

## 8. Docker 与部署

- `Dockerfile`（多阶段）：
  1. `node:20-alpine`：`pnpm install --frozen-lockfile && pnpm build` → `/app/web/dist`
  2. `maven:3.9-eclipse-temurin-8`：`mvn -B -DskipTests package`，并把 dist 复制进 jar 的 `static/`
  3. `eclipse-temurin:8-jre`：运行 jar，暴露 8080
- `docker-compose.yml`：`mysql:8.0`（utf8mb4，持久卷，healthcheck）+ `app`（depends_on healthy），
  环境变量：`DB_HOST/DB_PORT/DB_NAME/DB_USER/DB_PASSWORD`、`APP_JWT_SECRET`、`APP_INIT_ADMIN_*`、
  `SFM_APP_KEY/SFM_APP_CODE/SFM_WORKSPACE_CODE/SFM_BASE_URL`。
- `.env.example` 提供模板；`.env` gitignore。
- 前端构建产物由后端 `WebMvcConfig` 托管 `/` 与 SPA fallback（排除 `/api/**`）。

## 9. 测试与验证

- 后端：JUnit5 + Spring Boot Test + H2（MySQL 模式）覆盖：JWT 签发校验、登录成功/失败落库、
  强制改密拦截、角色拦截、用户 CRUD、记录分页查询、问答代理落库（mock SFM）。
- 前端：既有 26 用例保持通过；新增 auth store / 路由守卫纯逻辑测试（如可行）。
- 构建：`mvn -q package`、`pnpm build`、`pnpm test` 全绿。
- 说明：本机无 Docker，镜像无法本地构建验证；与本机 MySQL 缺失的联调以 H2 单测替代，
  真实部署验证需在用户环境执行 `docker compose up -d`。

## 10. 风险与边界

- SFM 网关 SSE 透传依赖 `HttpURLConnection` 流式读取，需处理超时（连接 10s，读超时 300s）。
- 管理员初始密码写在初始化脚本/环境变量中；首次登录强制改密。
- 无找回密码能力：密码遗忘只能由管理员重置。
- 删除用户不级联删除其问答记录（保留审计）。
