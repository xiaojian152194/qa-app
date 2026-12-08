# syntax=docker/dockerfile:1
# 多阶段构建：前端产物 -> 后端 fat jar -> 精简运行镜像
# 构建命令：docker compose up -d --build（或 docker build -t hep-qa .）

# ---- 1. 构建前端 ----
FROM node:20-alpine AS web-build
WORKDIR /app/web
RUN corepack enable
COPY web/package.json web/pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile
# 注意：web/public/login.mp4 会随源码一起复制，并由 vite 输出到 dist/
COPY web/ .
RUN pnpm build

# ---- 2. 构建后端（内含前端 dist） ----
FROM maven:3.9-eclipse-temurin-8 AS server-build
WORKDIR /app
COPY server/ /app/server/
COPY --from=web-build /app/web/dist /app/server/src/main/resources/static/
RUN cd /app/server && mvn -B -DskipTests package

# ---- 3. 运行 ----
FROM eclipse-temurin:8-jre
WORKDIR /app
COPY --from=server-build /app/server/target/qa-server-*.jar /app/app.jar
ENV TZ=Asia/Shanghai
EXPOSE 8999
ENTRYPOINT ["java","-jar","/app/app.jar"]
