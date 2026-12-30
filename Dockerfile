# syntax=docker/dockerfile:1
# 多阶段构建：前端产物 -> 后端 fat jar -> 精简运行镜像
#
# 缓存策略：
#   1) 前端依赖、后端 Maven 依赖各自使用 BuildKit cache mount，跨构建复用
#   2) 后端编译打包只依赖 server/pom.xml + server/src，源码不变时直接命中缓存
#   3) 前端 dist 通过 `jar uf` 注入已打包好的 jar，这一层很轻，不会触发 Maven 重打包
#
# 因此日常只改前端时，`docker compose up -d --build` 不会重新编译后端。
# 后端依赖走阿里云镜像（server/settings.xml），避免国内访问 Central 过慢。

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

# ---- 2. 后端编译打包（只依赖 pom + src；源码不变则跳过编译） ----
FROM maven:3.9-eclipse-temurin-8 AS server-build
WORKDIR /app/server
COPY server/settings.xml /app/settings.xml
COPY server/pom.xml ./
COPY server/src ./src
# 不加 -q：保留 BUILD/依赖下载日志，避免长时间无输出看起来像卡死
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -s /app/settings.xml -DskipTests package

# ---- 3. 注入前端静态资源（不触发重新编译，只更新 jar 内 static 目录） ----
FROM server-build AS assemble
COPY --from=web-build /app/web/dist /work/BOOT-INF/classes/static/
RUN cd /work \
    && JAR="$(ls /app/server/target/qa-server-*.jar | head -n 1)" \
    && jar uf "$JAR" BOOT-INF/classes/static \
    && echo "injected static into $JAR"

# 测试环境默认自签证书（生产环境请用学校正式证书覆盖挂载并修改环境变量）
RUN keytool -genkeypair -alias server -keyalg RSA -keysize 2048 -validity 3650 \
    -storetype PKCS12 -keystore /app/server.p12 -storepass changeit -keypass changeit \
    -dname "CN=117.73.22.90" -ext "SAN=IP:117.73.22.90,DNS:localhost"

# ---- 4. 运行 ----
FROM eclipse-temurin:8-jre
WORKDIR /app
COPY --from=assemble /app/server/target/qa-server-*.jar /app/app.jar
COPY --from=assemble /app/server.p12 /app/server.p12
ENV TZ=Asia/Shanghai
EXPOSE 8999
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
