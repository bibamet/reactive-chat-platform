package ru.itpark.websocketchat.presentation.message.dto

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes(
    JsonSubTypes.Type(value = WsIn.Join::class, name = "join"),
    JsonSubTypes.Type(value = WsIn.Leave::class, name = "leave"),
    JsonSubTypes.Type(value = WsIn.ChatCommandMessage::class, name = "message"),
)
sealed interface WsIn {

    data class Join(val chatId: Long) : WsIn
    data class Leave(val chatId: Long) : WsIn
    data class ChatCommandMessage(val chatId: Long, val text: String) : WsIn

}