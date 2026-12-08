# 后端与鉴权体系 实施计划

> **For agentic workers:** 按任务顺序执行，每任务完成后做「规范+质量」合并评审，通过后进入下一任务。步骤用 `- [ ]` 跟踪。

**Goal:** 为「高教社智能问答」新增 Java 1.8 Spring Boot 2.7 后端（JWT 登录、用户/权限管理、问答与登录记录、SFM 代理）+ 视频登录页 + 单镜像 Docker 部署。

**Architecture:** 单 Spring Boot 进程同源托管前端静态资源与 REST API；MySQL 8 持久化；后端代理 SFM 网关并落库问答记录。

**Tech Stack:** Java 1.8, Spring Boot 2.7.18, Maven, spring-boot-starter-web/jdbc/validation, mysql-connector-java 8.0.33, spring-security-crypto(BCrypt), jjwt 0.9.1, H2(test), JUnit5, Vue3 + antdv-next（既有）.

**Spec:** `docs/superpowers/specs/2026-12-08-backend-auth-design.md`

**通用约定**
- 仓库根 `D:\develop\企业云高教社语料库`，分支 `feat/backend-auth`（从 main 拉出）。
- 后端代码：`server/`；包名 `com.hep.qa`。
- 前端代码：`web/`。
- 本机无 Maven/Docker：Maven 下载到 `.tools/maven`（gitignore），Docker 只写文件不构建。
- 提交身份：`git -c user.name="dev" -c user.email="dev@local" commit`。

---

### Task 1: 后端骨架与构建链路

**Files:**
- Create: `server/pom.xml`、`server/src/main/java/com/hep/qa/QaApplication.java`、`server/src/main/resources/application.yml`、`server/src/test/resources/application-test.yml`
- Create: `server/src/main/resources/schema.sql`（DDL，见下）
- Create: `server/src/main/java/com/hep/qa/common/ApiResponse.java`、`server/src/main/java/com/hep/qa/common/GlobalExceptionHandler.java`、`server/src/main/java/com/hep/qa/web/HealthController.java`
- Create: `server/src/test/java/com/hep/qa/HealthSmokeTest.java`
- Create: `.tools/`（gitignore）；复制 `C:\Users\XiaoYu\Desktop\login.mp4` → `web/public/login.mp4`
- Modify: `.gitignore` 增加 `.tools/`、`server/target/`、`.env`

- [ ] **Step 1: pom.xml**

`server/pom.xml`：Spring Boot 2.7.18 parent，java.version 1.8；依赖：
`spring-boot-starter-web`、`spring-boot-starter-jdbc`、`spring-boot-starter-validation`、
`mysql:mysql-connector-java:8.0.33`（runtime）、`org.springframework.security:spring-security-crypto:5.7.11`、
`io.jsonwebtoken:jjwt:0.9.1`、`com.h2database:h2`（test）、`spring-boot-starter-test`（test）；
`spring-boot-maven-plugin` 打 fat jar。

- [ ] **Step 2: application.yml**

```yaml
server:
  port: 8080
spring:
  datasource:
    url: jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/${DB_NAME:hep_qa}?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: ${DB_USER:hep_qa}
    password: ${DB_PASSWORD:hep_qa}
    driver-class-name: com.mysql.cj.jdbc.Driver
  sql:
    init:
      mode: always
      schema-locations: classpath:schema.sql
      continue-on-error: false
  jackson:
    default-property-inclusion: non_null
app:
  jwt:
    secret: ${APP_JWT_SECRET:change-me-in-production-please-32chars}
    expire-hours: ${APP_JWT_EXPIRE_HOURS:8}
  init-admin:
    username: ${APP_INIT_ADMIN_USERNAME:admin@inspur.com}
    password: ${APP_INIT_ADMIN_PASSWORD:inspur@inspur.com}
  sfm:
    base-url: ${SFM_BASE_URL:https://ai-yuliao.hep.com.cn}
    app-key: ${SFM_APP_KEY:}
    app-code: ${SFM_APP_CODE:}
    workspace-code: ${SFM_WORKSPACE_CODE:}
```

测试用 `application-test.yml` 覆盖为 H2（`jdbc:h2:mem:hepqa;MODE=MySQL;DB_CLOSE_DELAY=-1`）并关闭 mysql 驱动。

- [ ] **Step 3: schema.sql（MySQL/H2 兼容：不用 ENGINE/CHARSET 子句）**

```sql
CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(64) NOT NULL UNIQUE,
  display_name VARCHAR(64) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role_code VARCHAR(32) NOT NULL DEFAULT 'user',
  status TINYINT NOT NULL DEFAULT 1,
  must_change_password TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  last_login_at DATETIME NULL
);
CREATE TABLE IF NOT EXISTS sys_role (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(64) NOT NULL,
  description VARCHAR(255)
);
CREATE TABLE IF NOT EXISTS sys_user_role (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id)
);
CREATE TABLE IF NOT EXISTS login_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL,
  username VARCHAR(64) NOT NULL,
  success TINYINT NOT NULL,
  ip VARCHAR(64),
  user_agent VARCHAR(255),
  message VARCHAR(255),
  login_at DATETIME NOT NULL
);
CREATE TABLE IF NOT EXISTS qa_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  username VARCHAR(64) NOT NULL,
  session_id VARCHAR(64),
  server_session_id VARCHAR(64),
  question TEXT NOT NULL,
  answer MEDIUMTEXT,
  citations_json MEDIUMTEXT,
  model VARCHAR(64),
  prompt_tokens INT,
  completion_tokens INT,
  total_tokens INT,
  first_token_rt INT,
  tokens_per_sec DECIMAL(10,2),
  cost_ms INT,
  status VARCHAR(16) NOT NULL,
  error_msg VARCHAR(500),
  created_at DATETIME NOT NULL,
  finished_at DATETIME NULL
);
CREATE INDEX IF NOT EXISTS idx_qa_user_time ON qa_record (user_id, created_at);
CREATE INDEX IF NOT EXISTS idx_qa_time ON qa_record (created_at);
```

> H2 支持 `CREATE INDEX IF NOT EXISTS`；MySQL 8 不支持 `IF NOT EXISTS` 的 CREATE INDEX。改为在 `sys_user_role` 等表内联索引不必要；对 qa_record 索引改用表内 `KEY` 定义（MySQL 语法）在 H2 不兼容。**折中**：索引语句单独放 `schema-mysql.sql`，测试用 `schema.sql` 无索引，启动时 MySQL 使用 `application.yml` 指向 `schema.sql`（无索引亦可）。保持 `schema.sql` 纯兼容 DDL，索引后续用迁移脚本或忽略。

- [ ] **Step 4: 骨架代码**

`QaApplication`：`@SpringBootApplication` + main。`HealthController`：`GET /api/health` 返回 `ApiResponse.ok(Map.of("status","UP"))`。
`ApiResponse<T>`：`success/errorMsg/data` 静态 `ok(data)`、`fail(msg)`。
`GlobalExceptionHandler`：`@RestControllerAdvice` 捕获 `ApiException(status,msg)`、参数校验异常 400、其余 500，统一 `ApiResponse`。

- [ ] **Step 5: 工具链（下载 Maven）**

```powershell
# 尝试官方下载，失败则用 archive
$url = "https://dlcdn.apache.org/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip"
# 下载到 .tools/maven.zip 解压到 .tools/apache-maven-3.9.9，校验 bin/mvn.cmd 存在
```
用下载的 mvn 执行构建：`& .tools\apache-maven-3.9.9\bin\mvn.cmd -q -DskipTests package`。

- [ ] **Step 6: 构建验证**

```powershell
& .tools\apache-maven-3.9.9\bin\mvn.cmd -q -DskipTests package
# 期望 target/qa-*.jar 存在
```
测试（H2）：`mvn test`（HealthSmokeTest 用 `@SpringBootTest(webEnvironment=RANDOM_PORT)` + `@ActiveProfiles("test")`，只验 context 加载与 /api/health 200）。

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "feat(server): Spring Boot 骨架、数据表与构建链路"
```

---

### Task 2: 安全与认证（JWT + 登录 + 强制改密）

**Files:**
- Create: `server/src/main/java/com/hep/qa/security/JwtUtil.java`、`PasswordConfig.java`、`UserContext.java`、`AuthInterceptor.java`、`RequireRole.java`、`RequireRoleInterceptor.java`、`WebConfig.java`
- Create: `server/src/main/java/com/hep/qa/user/UserEntity.java`、`UserRepository.java`（JdbcTemplate）
- Create: `server/src/main/java/com/hep/qa/auth/AuthController.java`、`AuthService.java`、`LoginRecordRepository.java`、`LoginRecordEntity.java`
- Create: `server/src/main/java/com/hep/qa/config/DataInitializer.java`
- Create: `server/src/main/java/com/hep/qa/common/ApiException.java`
- Test: `JwtUtilTest`、`AuthControllerTest`（MockMvc + H2）

- [ ] **Step 1: JWT**

`JwtUtil`：HS256，`sign(uid, username, role)` → token 字符串；`parse(token)` → claims；`setExpirationHours`。jjwt 0.9.1：`Jwts.builder().setSubject().claim(...).signWith(SignatureAlgorithm.HS256, secretBytes).compact()`；解析 `Jwts.parser().setSigningKey(secretBytes).parseClaimsJws(token)`。secret 用 UTF-8 bytes。

- [ ] **Step 2: 密码编码**

`PasswordConfig`：`@Bean PasswordEncoder passwordEncoder(){ return new BCryptPasswordEncoder(); }`（import org.springframework.security.crypto.password）。

- [ ] **Step 3: 拦截器**

`AuthInterceptor`：从 `Authorization` 取 Bearer → `jwtUtil.parse` → `UserContext.set(uid, username, role, mustChange)`；无/无效 token → 401 JSON。`mustChangePassword` 时不放行除白名单（`/api/auth/change-password`, `/api/auth/me`, `/api/auth/logout`）外的路径 → 403「请先修改初始密码」。
`RequireRoleInterceptor`：处理方法上 `@RequireRole("admin")` 注解，校验失败 403。
`WebConfig`：注册两个拦截器（`/api/**`）、放行 `/api/auth/login`、`/api/health`；静态资源与 SPA fallback 见 Task 4。

- [ ] **Step 4: 数据访问**

`UserRepository`（JdbcTemplate）：`findByUsername`、`findById`、`insert`、`update`、`delete`、`page(keyword,page,size)`、`count(keyword)`、`updatePassword`、`updateLastLogin`。
`LoginRecordRepository`：`insert(userId,username,success,ip,ua,message)`。

- [ ] **Step 5: 认证接口**

`AuthService`：
- `login(username,password,ip,ua)`：用户不存在/禁用/密码错 → 记录失败登录并抛 `ApiException(401,"用户名或密码错误")`；成功 → 记录成功登录、updateLastLogin、签发 token。
- `changePassword(old,new)`：校验旧密码（BCrypt matches），新密码长度 ≥6，更新 hash + `must_change_password=0`。

`AuthController`：`POST /api/auth/login`、`GET /api/auth/me`、`POST /api/auth/logout`（记录一条登出日志到 login_record message="logout"? 不必须，返回 ok）、`POST /api/auth/change-password`。
登录响应 `{token, user:{id,username,displayName,role,mustChangePassword}}`。

- [ ] **Step 6: 初始化管理员**

`DataInitializer implements CommandLineRunner`：若 `sys_user` 无数据 → insert admin（username/password 取自 app.init-admin，BCrypt，role=admin，must_change_password=1）；若无 `sys_role` → insert admin/user 两角色。幂等（count 判断）。

- [ ] **Step 7: 测试**

- `JwtUtilTest`：签发→解析 roundtrip，过期 token 抛异常。
- `AuthControllerTest`（MockMvc + H2 + `@ActiveProfiles("test")`）：
  1. 正确账号密码登录 200 且返回 token；
  2. 错误密码 401 且 `login_record` 有失败记录；
  3. 未带 token 访问 `/api/users` 401；
  4. `must_change_password=1` 的 token 访问 `/api/users` 403 且错误文案含「修改初始密码」；访问 `/api/auth/change-password` 放行（旧密码错误返回 401）。
- 运行 `mvn test`。

- [ ] **Step 8: Commit**

```bash
git add -A && git commit -m "feat(server): JWT 认证、登录与首登强制改密"
```

---

### Task 3: 用户管理 + 记录查询 API

**Files:**
- Create: `server/src/main/java/com/hep/qa/user/UserController.java`、`UserService.java`、`dto/UserCreateRequest.java`、`dto/UserUpdateRequest.java`、`dto/ResetPasswordRequest.java`
- Create: `server/src/main/java/com/hep/qa/record/QaRecordController.java`、`QaRecordService.java`、`QaRecordEntity.java`、`QaRecordRepository.java`、`LoginRecordController.java`
- Test: `UserControllerTest`、`RecordControllerTest`

- [ ] **Step 1: 用户管理**

`UserController`（全部 `@RequireRole("admin")`）：
- `GET /api/users?page&size&keyword` → `{total,list}`（list 不含 password_hash）
- `POST /api/users`：校验 username 唯一、密码 ≥6、role ∈ {admin,user}
- `PUT /api/users/{id}`：displayName/role/status；不能禁用/降级自己；不能删除/降级最后一个 admin
- `DELETE /api/users/{id}`：不能删自己；不能删最后一个 admin
- `POST /api/users/{id}/reset-password`：新密码 ≥6，置 `must_change_password=1`

- [ ] **Step 2: 记录查询**

`QaRecordController`（admin）：
- `GET /api/qa-records?page&size&userId&keyword&from&to`：时间倒序，keyword 匹配 question/answer，from/to 为 `yyyy-MM-dd HH:mm:ss`，返回分页 `{total,list}`（列表不含 citations_json 全文，详情接口返回）
- `GET /api/qa-records/{id}`：含 citations_json
`LoginRecordController`（admin）：
- `GET /api/login-records?page&size&userId&success&from&to`：时间倒序分页

- [ ] **Step 3: 测试**

- 非管理员访问 `/api/users` → 403；
- 管理员创建用户 → 列表可见；重复 username → 400；
- 删除最后一个 admin → 400；
- 重置密码后该用户登录返回 mustChangePassword=true；
- qa/login 记录分页与过滤（插入测试数据断言 total）。

- [ ] **Step 4: Commit**

```bash
git add -A && git commit -m "feat(server): 用户管理、问答与登录记录查询 API"
```

---

### Task 4: SFM 代理（SSE + 落库）与静态托管

**Files:**
- Create: `server/src/main/java/com/hep/qa/chat/ChatProxyController.java`、`SfmClient.java`、`ChatRecordService.java`、`dto/ChatRequest.java`、`dto/AdvancedConfig.java`（或复用 Map）
- Create: `server/src/main/java/com/hep/qa/kb/KbProxyController.java`
- Create: `server/src/main/java/com/hep/qa/web/SpaController.java`（或 WebConfig 资源处理 + 转发）
- Test: `ChatProxyTest`（本地 mock SFM，用 `com.sun.net.httpserver.HttpServer`）

- [ ] **Step 1: Chat 代理**

`ChatProxyController`：`POST /api/chat/completions` 返回 `SseEmitter`（timeout 0）。流程：
1. 读取 body（messages 最后一条 content 作为 question，`session_id` 从 header `x-session-id` 或 body 取，`requestedSessionId` 前端传）。
2. `ChatRecordService.begin(user, question, sessionId)` → insert qa_record(status=pending) 返回 id。
3. 后台线程 `SfmClient.streamChat(requestJson, callback)`：`HttpURLConnection` POST `https://.../opentrek-chat/v2/completions`，headers `Authorization: Bearer {app-key}`, `appCode`, `Content-Type: application/json`, `Accept: text/event-stream`；读 `BufferedReader` 逐行；对 `data: ` 行：解析 JSON 提取：
   - `message.type == "text"` → `answer += message.content`
   - `message.type == "doc_citations"` → 保存 `features.doc_citations` JSON
   - `message.type == "statistics"` → 保存统计字段
   - 外层 `id` → serverSessionId
   - 原样 `emitter.send(SseEmitter.event().data(line))`（保持 `data: ` 前缀由前端解析；SseEmitter 的 `data()` 会自行加 `data:`，故传原始 JSON 字符串即可，前端解析器兼容）
4. 结束：`ChatRecordService.finish(id, answer, citations, stats, status)`；异常：`fail(id, msg)`。
5. 客户端断开：catch `IOException` → status=stopped。

> 简化：前端 `sseParser` 期望行以 `data:` 开头；SseEmitter 输出格式为 `data:{...}\n\n`，兼容。

- [ ] **Step 2: KB 代理**

`KbProxyController`：`POST /api/kb/list`（`@RequireRole("admin")`）→ `HttpURLConnection` 调 SFM `/gateway/kortex/api/kb/list`，注入 `Authorization` + `x-sfm-workspacecode`，透传 body，返回原始 JSON（HTTP 状态透传）。

- [ ] **Step 3: 静态资源与 SPA fallback**

`WebConfig`：`addResourceHandlers` 映射 `/` → `classpath:/static/`；`addViewControllers` 将无扩展名非 `/api/**` 路径转发 `forward:/index.html`（实现 history 路由）。

- [ ] **Step 4: 测试**

`ChatProxyTest`：起 `HttpServer` 模拟 SFM，返回 3 条 SSE（progress/text x2/statistics），用 MockMvc 调 `/api/chat/completions`，断言：SSE 响应包含数据；`qa_record` 落库 status=success 且 answer 拼接正确。KB 代理测试：mock 返回 200 JSON 透传。

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(server): SFM 问答/知识库代理与问答记录落库"
```

---

### Task 5: 前端登录页 + 鉴权基础设施

**Files:**
- Create: `web/src/stores/auth.ts`、`web/src/api/http.ts`、`web/src/views/LoginView.vue`、`web/src/views/ForcePasswordView.vue`
- Modify: `web/src/router/index.ts`（守卫）、`web/src/App.vue`（按角色菜单）、`web/src/api/chat.ts`、`web/src/api/kb.ts`（走 /api 不变，但指向后端语义路径 `/api/chat/completions`、`/api/kb/list`）
- Create: `web/public/login.mp4`（Task 1 已复制）
- Test: `web/src/stores/auth.test.ts`（本地 token 读写/清除、角色判断）

- [ ] **Step 1: http 封装**

`http.ts`：`request(path, {method, body, headers})` → fetch `/api...`，自动加 `Authorization`（token 从 localStorage），非 2xx 解析 `errorMsg` 抛 `HttpError(status,msg)`；401 → 清 token 并 `location.href='/login'`。

- [ ] **Step 2: auth store**

`stores/auth.ts`：state `token/user`；actions `login(username,password)`、`logout()`、`fetchMe()`、`changePassword(old,new)`；getters `isAdmin`、`mustChangePassword`；localStorage key `gjswz-token`/`gjswz-user`。

- [ ] **Step 3: 路由守卫**

无 token → `/login`；有 token 且 `mustChangePassword` → 强制 `/force-password`；非 admin 访问 admin 路由 → 重定向 `/chat`；已登录访问 `/login` → `/chat`。

- [ ] **Step 4: 登录页（视频）**

`LoginView.vue`：左侧视频 `login.mp4`（muted autoplay loop playsinline object-fit cover）+ 暗色渐变；右侧白底表单（标题、用户名、密码、登录按钮、错误提示）；样式贴近参考图（主色 #5b5bd6）。登录成功后按 mustChangePassword 跳转。

- [ ] **Step 5: 强制改密页**

`ForcePasswordView.vue`：旧密码/新密码/确认；成功 → 清 mustChange 标记 → `/chat`。

- [ ] **Step 6: App 菜单按角色**

admin：智能问答 / 知识库 / 问答记录 / 登录记录 / 用户管理；user：智能问答。右上角显示用户名 + 退出。

- [ ] **Step 7: 测试与提交**

`pnpm test` 全绿（新增 auth store 用例）；`vue-tsc` 通过。

```bash
git add -A && git commit -m "feat(web): 视频登录页、JWT 鉴权与角色路由"
```

---

### Task 6: 前端管理页面

**Files:**
- Create: `web/src/views/UsersView.vue`、`QaRecordsView.vue`、`LoginRecordsView.vue`
- Create: `web/src/api/users.ts`、`web/src/api/records.ts`
- Modify: `web/src/router/index.ts`（挂载三个路由）

- [ ] **Step 1: 用户管理页**

表格（账号/姓名/角色/状态/创建时间/最后登录），新建/编辑/删除/重置密码，禁用/启用，分页与关键词搜索；仅 admin。

- [ ] **Step 2: 问答记录页**

表格（时间/用户/问题截断/状态/耗时/总 token），行展开或抽屉显示答案与引用；按用户、关键词、时间范围过滤；分页。

- [ ] **Step 3: 登录记录页**

表格（时间/账号/结果/ IP/UA/说明），按成功失败与时间过滤；分页。

- [ ] **Step 4: 验证与提交**

`vue-tsc` + `pnpm test`；`pnpm build`。

```bash
git add -A && git commit -m "feat(web): 用户管理、问答记录、登录记录页面"
```

---

### Task 7: 前端接后端 + 单镜像构建验证

**Files:**
- Modify: `web/src/api/chat.ts`（`/api/chat/completions`，保留 SSE 解析与 401 处理）、`web/src/api/kb.ts`
- Modify: `web/vite.config.ts`（dev 代理 `/api` → `http://localhost:8080`，移除 SFM 直连与密钥注入）
- Modify: `web/package.json` build 脚本补充静态产物复制到 server（可选脚本）

- [ ] **Step 1: 接口切换**

`chat.ts`：POST `/api/chat/completions`，body `{messages, stream:true, advanced_config}` + header `x-session-id`；响应仍为 SSE，沿用解析器。
`kb.ts`：POST `/api/kb/list`。
`vite.config.ts`：`proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: true } }`，删除 SFM 直连与密钥注入。

- [ ] **Step 2: 单镜像产物验证**

```powershell
cd web; pnpm build
# 将 dist/* 复制到 server/src/main/resources/static/
cd ..\server; mvn -q -DskipTests package
# 启动 jar（H2/无 MySQL 时可用 test profile？）—— 至少验证 jar 内含 static/index.html
```

- [ ] **Step 3: 提交**

```bash
git add -A && git commit -m "feat(web): 前端接入后端 API，单镜像静态资源"
```

---

### Task 8: Docker、compose 与文档

**Files:**
- Create: `Dockerfile`、`docker-compose.yml`、`.dockerignore`、`.env.example`（根）
- Modify: `README.md`（后端、部署、默认账号说明）

- [ ] **Step 1: Dockerfile**

多阶段：
1. `node:20-alpine`：`pnpm install --frozen-lockfile` + `pnpm build`（web）
2. `maven:3.9-eclipse-temurin-8`：复制 `server/` + 前端 `dist` 到 `static/`，`mvn -B -DskipTests package`
3. `eclipse-temurin:8-jre`：复制 jar，`EXPOSE 8080`，`ENTRYPOINT ["java","-jar","/app/app.jar"]`

- [ ] **Step 2: docker-compose.yml**

`mysql:8.0`（`MYSQL_DATABASE=hep_qa`，字符集 utf8mb4，volume `mysql_data`，healthcheck `mysqladmin ping`）+ `app`（build .，depends_on healthy，环境变量 DB_*、APP_JWT_SECRET、APP_INIT_ADMIN_*、SFM_*，端口 8080:8080）。

- [ ] **Step 3: README 更新**

补充：架构图、后端启动（需 MySQL）、Docker 部署三条命令、默认管理员与首登改密、环境变量表、开发态同时起后端与 `pnpm dev`。

- [ ] **Step 4: 最终验证**

- 后端 `mvn test` 全绿；
- 前端 `pnpm test` / `pnpm build`；
- 检查 Dockerfile 语法与阶段路径（不实际 build，记录说明）。

- [ ] **Step 5: 提交**

```bash
git add -A && git commit -m "feat: Docker 镜像、compose 部署与文档"
```

---

## Self-Review

- Spec §3 数据模型 → Task 1 schema.sql ✓
- Spec §4 鉴权/强制改密/角色 → Task 2 ✓
- Spec §5 接口清单 → Task 2/3/4 ✓
- Spec §6 代理落库 → Task 4 ✓
- Spec §7 前端页面/视频 → Task 5/6 ✓
- Spec §8 Docker → Task 8 ✓
- Spec §9 测试 → 各任务测试 + Task 8 最终验证 ✓
- 已知环境限制：无 Docker，镜像不本地构建；MySQL 用 H2 测试替代 ✓
