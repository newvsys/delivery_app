# ─────────────────────────────────────────────
# Stage 1: Build the application
# ─────────────────────────────────────────────
FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /build

# Copy Maven wrapper and POM first (layer-cache friendly)
COPY mvnw ./
COPY .mvn .mvn
COPY pom.xml ./

# Fix Windows line endings (CRLF) and make the wrapper executable
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw

# Download dependencies (cached unless pom.xml changes)
RUN ./mvnw dependency:go-offline -B

# Copy the source and build the fat JAR (tests run separately in CI)
COPY src ./src
RUN ./mvnw package -B -DskipTests

# ─────────────────────────────────────────────
# Stage 2: Runtime image
# ─────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Timezone data (TZ=Asia/Kolkata is set via compose / below)
RUN apk add --no-cache tzdata
ENV TZ=Asia/Kolkata

# Create a non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup \
    && mkdir -p /app/logs \
    && chown -R appuser:appgroup /app

# Copy the fat JAR from the builder stage
COPY --from=builder --chown=appuser:appgroup /build/target/*.jar app.jar

EXPOSE 8080

# JVM tuning: container-aware memory settings
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

USER appuser

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=5 \
  CMD wget -qO- http://localhost:8080/api/actuator/health || exit 1

# Shell form so $JAVA_OPTS is expanded
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]

