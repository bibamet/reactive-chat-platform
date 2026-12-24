package ru.itpark.oauth2loginkeycloak.infrastructure.grpc.dto

import java.time.Instant

data class ChatMessageDto(
    val id: Long,
    val chatId: Long,
    val senderId: Long,
    val text: String,
    val timestamp: Instant,
    val messageId: String,
)
