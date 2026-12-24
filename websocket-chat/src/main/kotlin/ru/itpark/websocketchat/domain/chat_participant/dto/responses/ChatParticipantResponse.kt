package ru.itpark.websocketchat.domain.chat_participant.dto.responses

import java.sql.Timestamp
import java.time.Instant

class ChatParticipantResponse(
    val userId: Long,
    val roleInChat: String,
    val joinedAt: Timestamp
)
