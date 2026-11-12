#set( $caps = ",${capabilities}," )
# Multi-stage build. Preferir `mvn jib:dockerBuild` (plugin ya en el pom) para
# desarrollo local -- este Dockerfile es para pipelines que no tengan Docker-in-Docker con jib.
#if( $caps.contains(",spa,") )
# Imagen no-alpine: frontend-maven-plugin descarga el Node de glibc, que no corre en musl.
FROM maven:3.9.11-eclipse-temurin-25 AS build
#else
FROM maven:3.9.11-eclipse-temurin-25-alpine AS build
#end
WORKDIR /app
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B dependency:go-offline
COPY src ./src
#if( $caps.contains(",spa,") )
COPY frontend ./frontend
#end
RUN --mount=type=cache,target=/root/.m2 mvn -B -DskipTests package

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
