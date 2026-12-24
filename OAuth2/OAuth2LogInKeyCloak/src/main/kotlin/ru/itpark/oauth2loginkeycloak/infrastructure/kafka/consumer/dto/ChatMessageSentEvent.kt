package ru.itpark.oauth2loginkeycloak.infrastructure.kafka.consumer.dto

import java.time.Instant
import java.util.*

class ChatMessageSentEvent(
    val eventVersion: Int = 1,
    val eventType: String = "ChatMessageSent",
    val chatId: Long,
    val senderId: Long,
    val text: String,
    val createdAt: Instant = Instant.now(),
    val message_id: UUID
) {
}