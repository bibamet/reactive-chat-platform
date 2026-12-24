# syntax=docker/dockerfile:1

FROM eclipse-temurin:21-jdk AS builder

WORKDIR /workspace

# Общая библиотека
COPY chat-events-contracts/ ./chat-events-contracts/

# BFF
COPY OAuth2/OAuth2LogInKeyCloak/ \
     ./OAuth2/OAuth2LogInKeyCloak/

WORKDIR /workspace/OAuth2/OAuth2LogInKeyCloak

RUN chmod +x ./gradlew

RUN --mount=type=cache,id=portfolio-gradle-v1,target=/root/.gradle,sharing=locked \
    ./gradlew --no-daemon clean bootJar

FROM eclipse-temurin:21-jre

RUN groupadd --gid 10001 bff \
    && useradd \
        --uid 10001 \
        --gid 10001 \
        --no-create-home \
        --shell /usr/sbin/nologin \
        bff

WORKDIR /app

COPY --from=builder \
    /workspace/OAuth2/OAuth2LogInKeyCloak/build/libs/*-SNAPSHOT.jar \
    /app/app.jar

USER 10001:10001

ENTRYPOINT ["java", "-jar", "/app/app.jar"]