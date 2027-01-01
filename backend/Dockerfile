# Multi-stage production Dockerfile for MicroIDE Backend + Obsidian Studio Web UI (Java 21, non-root, pinned image tags).
FROM eclipse-temurin:21.0.6_7-jdk-alpine AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
COPY src ./src
RUN chmod +x ./gradlew && ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21.0.6_7-jre-alpine AS runtime
# Pull Alpine security fixes published after the pinned base tag (Trivy CRITICAL/HIGH gate, MI-152).
RUN apk upgrade --no-cache
RUN addgroup -g 10001 -S microide && adduser -u 10001 -S microide -G microide
WORKDIR /app
COPY --from=build /src/build/libs/*.jar /app/app.jar
RUN chown -R microide:microide /app
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=25s --retries=3 \
  CMD sh -c 'wget -qO- "http://127.0.0.1:${PORT:-8080}/actuator/health/readiness" || exit 1'
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70.0", "-jar", "/app/app.jar"]
