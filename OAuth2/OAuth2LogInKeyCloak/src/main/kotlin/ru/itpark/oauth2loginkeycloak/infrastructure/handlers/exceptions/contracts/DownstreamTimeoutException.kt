package ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts

class DownstreamTimeoutException(
    val msg: String
) : RuntimeException(msg) {
}