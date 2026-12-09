# syntax=docker/dockerfile:1
# 多阶段构建：前端产物 -> 后端 fat jar -> 精简运行镜像
#
# 缓存策略：
#   1) 前端依赖、后端 Maven 依赖各自独立成层，仅依赖文件变化时才重新下载
#   2) 后端编译打包只依赖 server/src，源码不变时直接命中缓存，不会重复编译
#   3) 前端 dist 通过 `jar uf` 注入已打包好的 jar，这一层很轻，不会触发 Maven 重打包
#
# 因此日常只改前端时，`docker compose up -d --build` 不会重新编译后端。

# ---- 1. 构建前端 ----
FROM node:20-alpine AS web-build
WORKDIR /app/web
RUN corepack enable
COPY web/package.json web/pnpm-lock.yaml ./
RUN --mount=type=cache,target=/root/.local/share/pnpm/store \
    pnpm install --frozen-lockfile
# 注意：web/public/login.mp4 会随源码一起复制，并由 vite 输出到 dist/
COPY web/ .
RUN pnpm build

# ---- 2. 后端依赖（server/pom.xml 不变则命中缓存） ----
FROM maven:3.9-eclipse-temurin-8 AS server-deps
WORKDIR /app/server
COPY server/pom.xml ./
# go-offline 仅用于预热缓存，个别插件解析失败不影响后续 package
RUN --mount=type=cache,target=/root/.m2 \
    (mvn -B -q -DskipTests dependency:go-offline || true)

# ---- 3. 后端编译打包（只依赖 server/src；源码不变则跳过编译） ----
FROM server-deps AS server-build
COPY server/src ./src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -DskipTests package

# ---- 4. 注入前端静态资源（不触发重新编译，只更新 jar 内 static 目录） ----
FROM server-build AS assemble
COPY --from=web-build /app/web/dist /work/BOOT-INF/classes/static/
RUN cd /work \
    && JAR="$(ls /app/server/target/qa-server-*.jar | head -n 1)" \
    && jar uf "$JAR" BOOT-INF/classes/static \
    && echo "injected static into $JAR"

# ---- 5. 运行 ----
FROM eclipse-temurin:8-jre
WORKDIR /app
COPY --from=assemble /app/server/target/qa-server-*.jar /app/app.jar
ENV TZ=Asia/Shanghai
EXPOSE 8999
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
