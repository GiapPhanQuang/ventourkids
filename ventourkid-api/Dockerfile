# Runtime-only image. Build the JAR on the host first (reuses your local Maven cache):
#   cd 05-Development/ventourkid-api && mvn -B -DskipTests package
#   docker compose build ventourkid-api
#
# Do not run Maven inside Docker — dependency download is too slow on many networks.

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY target/*.jar app.jar
RUN mkdir -p data && chown -R appuser:appgroup app.jar data

USER appuser
EXPOSE 8080

ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "app.jar"]
