# syntax=docker/dockerfile:1

FROM node:22-alpine AS frontend-build
WORKDIR /build/frontend

COPY frontend/package*.json ./
RUN npm ci

COPY frontend/ ./
RUN npm run build

FROM maven:3.9.11-eclipse-temurin-21 AS backend-build
WORKDIR /build

COPY pom.xml ./
COPY src ./src
COPY --from=frontend-build /build/frontend/dist ./src/main/resources/static

RUN mvn -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

ENV FANQIE_SERVER_PORT=8080 \
    FANQIE_DB_URL="jdbc:mysql://mysql:3306/fanqie?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=utf8" \
    FANQIE_DB_USERNAME=fanqie \
    FANQIE_DB_PASSWORD="" \
    DEEPSEEK_BASE_URL=https://api.deepseek.com \
    DEEPSEEK_MODEL=deepseek-chat \
    DEEPSEEK_API_KEY="" \
    FANQIE_AGENT_TIMEOUT_SECONDS=45 \
    JAVA_OPTS=""

COPY --from=backend-build /build/target/fanqie-pomodoro-1.0-SNAPSHOT.jar ./app.jar

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
  CMD wget -qO- "http://127.0.0.1:${FANQIE_SERVER_PORT}/api/settings" >/dev/null || exit 1

CMD ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
