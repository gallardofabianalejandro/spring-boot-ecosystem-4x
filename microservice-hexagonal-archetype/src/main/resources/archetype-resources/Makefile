.PHONY: build test run image push

build:
	mvn -B clean install

test:
	mvn -B test

run:
	mvn -B spring-boot:run

image:
	mvn -B jib:dockerBuild

push:
	mvn -B jib:build
