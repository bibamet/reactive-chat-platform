package ru.itpark.websocketchat.presentation.message.dto.responses

import java.time.Instant
import java.util.UUID

data class ChatMessageResponse(
    val chatId: Long,
    val senderId: Long,
    var senderName: String?,
    val text: String,
    val timestamp: Instant,
    val message_id: UUID,
)
