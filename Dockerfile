# ---------- Stage 1: 前端构建 ----------
# --platform=$BUILDPLATFORM：产物是静态文件，与目标架构无关，用本机架构原生跑，避免 QEMU 模拟拖慢/崩
FROM --platform=$BUILDPLATFORM node:20-bookworm AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
# vite.config.js 中 outDir 指到 ../src/main/resources/static，构建后产物落在那里
RUN npm run build

# ---------- Stage 2: 后端打包 ----------
# jar 是字节码，同样平台无关；只有 Stage3 的 JRE 需要跟随目标架构
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /app
# 先拷 pom 做依赖缓存层，源码变动不重下依赖
COPY pom.xml ./
RUN mvn -B dependency:go-offline
COPY src ./src
# 用前端构建产物覆盖 static/（含 index.html、assets/）
COPY --from=frontend /app/src/main/resources/static ./src/main/resources/static
RUN mvn -B clean package -DskipTests

# ---------- Stage 3: 运行 ----------
FROM eclipse-temurin:17-jre-jammy
# POI 的 autoSizeColumn 走 AWT 字体度量，缺字体会抛 "No X11 descriptor"，且中文导出变方块
RUN apt-get update && apt-get install -y --no-install-recommends \
        fontconfig fonts-wqy-zenhei curl tzdata \
    && rm -rf /var/lib/apt/lists/* \
    && fc-cache -f \
    && ln -sf /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone

WORKDIR /app
RUN mkdir -p /app/logs /app/backups
COPY --from=backend /app/target/house-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080
ENV JAVA_OPTS="-Xms256m -Xmx512m" \
    SERVER_PORT=8080 \
    TZ=Asia/Shanghai

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD curl -fsS http://localhost:${SERVER_PORT}/ || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]