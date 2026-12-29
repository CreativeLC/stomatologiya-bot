# ==============================================================================
# Stage 1: Maven va Java 21 yordamida JAR yig'ish
# ==============================================================================
FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src
RUN mvn clean package -DskipTests -B

# ==============================================================================
# Stage 2: Minimal JRE 21 Runtime
# ==============================================================================
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=build /app/target/telegram-booking-bot-*.jar app.jar
RUN chown appuser:appgroup app.jar

USER appuser
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD sh -c 'wget -qO- http://localhost:${PORT:-8080}/actuator/health || exit 1'

# 512 MB bepul cloud tariflarda (masalan Render) OOM bo'lmasligi uchun tejamkor JVM sozlamalari
ENTRYPOINT ["java", "-XX:+UseSerialGC", "-XX:MaxRAMPercentage=60.0", "-Xss512k", "-jar", "/app/app.jar"]
