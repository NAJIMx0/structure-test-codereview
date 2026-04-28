# ============================================================
# Multi-stage Dockerfile for auth-service (Spring Boot)
# Stage 1: Build with Maven
# Stage 2: Run with minimal JRE image
# ============================================================

# Stage 1 — Build
FROM eclipse-temurin:17-jdk-alpine AS build

WORKDIR /app

# Copy Maven wrapper and pom.xml first (Docker layer caching)
# If only source code changes, this layer (dependencies) is reused
COPY pom.xml .
COPY mvnw .
COPY .mvn .mvn

# Download dependencies (cached if pom.xml unchanged)
RUN ./mvnw dependency:go-offline -B

# Copy source code and build
COPY src ./src
RUN ./mvnw package -DskipTests -B

# Stage 2 — Run
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# Create non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Copy only the built jar from the build stage
COPY --from=build /app/target/*.jar app.jar

# Change ownership to non-root user
RUN chown appuser:appgroup app.jar
USER appuser

EXPOSE 8081

# JVM tuning for containers:
# -XX:+UseContainerSupport → respect Docker memory limits
# -XX:MaxRAMPercentage=75  → use up to 75% of container RAM for heap
ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-jar", "app.jar"]
