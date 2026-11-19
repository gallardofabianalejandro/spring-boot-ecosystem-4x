.PHONY: build test run image push format local-up local-down

build:
	mvn -B clean install

test:
	mvn -B test

run:
	mvn -B spring-boot:run -Dspring-boot.run.profiles=local

image:
	mvn -B -DskipTests package jib:dockerBuild

push:
	mvn -B -DskipTests package jib:build -Djib.to.tags=latest

format:
	mvn -B spotless:apply

local-up:
	docker compose up -d --wait

local-down:
	docker compose down
