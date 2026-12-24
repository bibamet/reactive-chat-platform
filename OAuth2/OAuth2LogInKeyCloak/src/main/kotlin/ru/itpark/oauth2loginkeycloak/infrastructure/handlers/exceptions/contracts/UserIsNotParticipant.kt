package ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts

import org.apache.kafka.common.protocol.types.Field

class UserIsNotParticipant(
    private val info: String
) : RuntimeException(info) {
}