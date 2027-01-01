ARG REGISTRY=docker.io
FROM ${REGISTRY}/library/maven:3.9.11-eclipse-temurin-17 AS build
ARG MAVEN_MIRROR_URL=https://repo.maven.apache.org/maven2
WORKDIR /build
COPY pom.xml settings.xml ./
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -s settings.xml package
FROM ${REGISTRY}/library/eclipse-temurin:17.0.18_8-jre-jammy
WORKDIR /srv
RUN mkdir uploads && chown 10001:10001 uploads
COPY --from=build /build/target/guard.jar .
COPY --from=build /build/target/classes/Probe.class .
USER 10001:10001
ENTRYPOINT ["java","-Duser.timezone=UTC","-jar","guard.jar"]
