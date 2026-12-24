# syntax=docker/dockerfile:1

FROM eclipse-temurin:21-jdk AS builder

WORKDIR /workspace

# Общая библиотека
COPY chat-events-contracts/ ./chat-events-contracts/

# WS Chat
COPY websocket-chat/ ./websocket-chat/

WORKDIR /workspace/websocket-chat

RUN chmod +x ./gradlew

RUN --mount=type=cache,id=portfolio-gradle-v1,target=/root/.gradle,sharing=locked \
    ./gradlew --no-daemon clean bootJar

FROM eclipse-temurin:21-jre

RUN groupadd --gid 10002 chat \
    && useradd \
        --uid 10002 \
        --gid 10002 \
        --no-create-home \
        --shell /usr/sbin/nologin \
        chat

WORKDIR /app

COPY --from=builder \
    /workspace/websocket-chat/build/libs/*-SNAPSHOT.jar \
    /app/app.jar

RUN install -d -m 0700 -o 10002 -g 10002 \
    /var/lib/chat-jwt \
    /var/lib/chat-jwt/keys

USER 10002:10002

ENTRYPOINT ["java", "-jar", "/app/app.jar"]