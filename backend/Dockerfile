# syntax=docker/dockerfile:1.7

# ---- Build stage -----------------------------------------------------------
FROM eclipse-temurin:25-jdk AS build

WORKDIR /workspace

# Résolution des dépendances en premier pour préserver le cache Docker entre builds.
COPY gradlew settings.gradle.kts gradle.properties build.gradle.kts lombok.config ./
COPY gradle ./gradle
COPY openapi ./openapi
RUN --mount=type=cache,target=/root/.gradle \
    chmod +x gradlew \
    && ./gradlew --no-daemon dependencies > /dev/null

COPY src ./src
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon bootJar -x test

# ---- Runtime stage ---------------------------------------------------------
FROM eclipse-temurin:25-jre-alpine AS runtime

RUN addgroup --system --gid 1001 agriparcelle \
    && adduser --system --uid 1001 --ingroup agriparcelle agriparcelle

WORKDIR /app

COPY --from=build --chown=agriparcelle:agriparcelle /workspace/build/libs/*.jar /app/agriparcelle.jar

USER agriparcelle

EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseSerialGC -XX:+UseContainerSupport -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD wget -qO- "http://127.0.0.1:${PORT:-8080}/actuator/health" | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/agriparcelle.jar"]
