package ru.itpark.websocketchat.presentation.message.dto

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import java.util.UUID

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes(
    JsonSubTypes.Type(value = WsOut.UserJoined::class, name = "userJoined"),
    JsonSubTypes.Type(value = WsOut.UserLeft::class, name = "userLeft"),
    JsonSubTypes.Type(value = WsOut.ChatCommandResponse::class, name = "response"),
    JsonSubTypes.Type(value = WsOut.Error::class, name = "error"),
)
sealed interface WsOut {

    data class UserJoined(val userId: Long, val chatId: Long, val username: String) : WsOut
    data class UserLeft(val userId: Long, val chatId: Long, val username: String) : WsOut
    data class ChatCommandResponse(
        val chatId: Long,
        val senderId: Long,
        val senderName: String,
        val text: String,
        val timestamp: String,
        val message_id: UUID,
    ) : WsOut

    data class Error(val message: String) : WsOut

}