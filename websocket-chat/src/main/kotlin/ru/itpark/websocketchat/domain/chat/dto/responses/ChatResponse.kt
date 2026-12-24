package ru.itpark.websocketchat.domain.chat.dto.responses

import ru.itpark.websocketchat.domain.chat_participant.dto.responses.ChatParticipantResponse
import java.sql.Timestamp

data class ChatResponse(
    val id: Long,
    val title: String,
    val createdBy: Long,
    val createdAt: Timestamp,
    var participants: List<ChatParticipantResponse>?,
)

fun Timestamp.toProtoTimestamp() : com.google.protobuf.Timestamp = com.google.protobuf.Timestamp.newBuilder()
        .setSeconds((this.time - (this.nanos / 1000000)) / 1000)
        .setNanos(this.nanos)
        .build()
