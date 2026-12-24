package ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts

class CustomUserNotFoundException(private val info: String) : RuntimeException(info) {
}