# Multi-stage build. Preferir `mvn jib:dockerBuild` (plugin ya en el pom) para
# desarrollo local -- este Dockerfile es para pipelines que no tengan Docker-in-Docker con jib.
FROM maven:3.10.0-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -DskipTests package

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
