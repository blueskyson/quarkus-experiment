# Generic runner for a prebuilt Spring Boot jar — used to benchmark the
# Tomcat vs Jetty profiles under identical resource constraints.
# Build: docker build --build-arg JAR_FILE=<path-to-jar> -f docker/servlet-bench/Dockerfile -t <tag> <context>
FROM eclipse-temurin:21-jre-alpine
ARG JAR_FILE
COPY ${JAR_FILE} /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
