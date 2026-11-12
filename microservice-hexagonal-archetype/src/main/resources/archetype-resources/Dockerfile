#set( $caps = ",${capabilities}," )
# ATENCION: este Dockerfile solo funciona si platform-parent, platform-bom y los starters estan publicados en un
# repositorio Maven que el contenedor pueda alcanzar. Hoy solo existen en el ~/.m2 local, y el build falla en
# `dependency:go-offline` con "Non-resolvable parent POM: platform-parent" (verificado 2026-11-12).
# Mientras tanto usar `mvn jib:dockerBuild` (plugin ya en el pom, verificado: la imagen arranca y sirve la API y el SPA).
# Multi-stage build, para pipelines que no tengan Docker-in-Docker con jib una vez publicados los artefactos.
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
