package ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts

class DownstreamUnavailableException(
    val msg: String
) : RuntimeException(msg) {
}