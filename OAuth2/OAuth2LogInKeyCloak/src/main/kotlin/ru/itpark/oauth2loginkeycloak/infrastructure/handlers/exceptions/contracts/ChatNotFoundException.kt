package ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts

data class ChatNotFoundException(
    private val info: String
) : RuntimeException(info)
