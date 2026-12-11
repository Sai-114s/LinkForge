# syntax=docker/dockerfile:1

FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /app

# Cache Maven dependencies separately from application source
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Build the production fat JAR
COPY src ./src
RUN mvn clean package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Run as a non-root user for container security
RUN addgroup -S linkforge && adduser -S linkforge -G linkforge

COPY --from=builder /app/target/linkforge-*.jar /app/app.jar
RUN chown -R linkforge:linkforge /app

USER linkforge

ENV PORT=10000
EXPOSE 10000

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider "http://localhost:${PORT}/actuator/health/liveness" || exit 1

# Tuned for 512 MB free-tier containers (Render) while preserving headroom for metaspace & Netty buffers
ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:InitialRAMPercentage=30.0", \
  "-XX:MaxRAMPercentage=65.0", \
  "-XX:MaxMetaspaceSize=140m", \
  "-Xss512k", \
  "-Duser.timezone=UTC", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "/app/app.jar"]
