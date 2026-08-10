# ── Stage 1: cache dependencies ─────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-17-alpine AS deps
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:resolve dependency:resolve-sources -q

# ── Stage 2: build ───────────────────────────────────────────────────────────
FROM deps AS build
COPY src ./src
RUN mvn clean package -Dmaven.test.skip=true -q

# ── Stage 3: minimal runtime image ───────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine AS runtime
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build /app/target/*.jar app.jar
RUN mkdir -p data && chown -R appuser:appgroup app.jar data

USER appuser
EXPOSE 8080

ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "app.jar"]
