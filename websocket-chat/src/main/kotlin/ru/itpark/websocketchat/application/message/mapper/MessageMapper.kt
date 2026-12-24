package ru.itpark.websocketchat.application.message.mapper

import org.mapstruct.Mapper
import org.mapstruct.Mapping
import ru.itpark.grpc.chat.GetChatMessagesResponse
import ru.itpark.websocketchat.domain.message.Message
import ru.itpark.websocketchat.infrastructure.grpc.extensions.AdditionalFunctions
import ru.itpark.websocketchat.presentation.message.dto.WsIn
import ru.itpark.websocketchat.presentation.message.dto.WsOut
import ru.itpark.websocketchat.presentation.message.dto.commands.ChatMessageCommand
import ru.itpark.websocketchat.presentation.message.dto.responses.ChatMessageResponse

@Mapper(
    componentModel = "spring",
    imports = [AdditionalFunctions::class])
interface MessageMapper {

    @Mapping(target = "timestamp", expression = "java(Instant.now())")
    @Mapping(target = "messageId", expression = "java(UUID.randomUUID())")
    fun toMessage(command: ChatMessageCommand): Message
    @Mapping(target = "message_id", source = "messageId")
    fun toResponse(msg: Message): ChatMessageResponse
    fun toDto(command: WsIn.ChatCommandMessage): ChatMessageCommand

    @Mapping(target = "timestamp", expression = "java(msg.getTimestamp().toString())")
    fun toResponseWs(msg: ChatMessageResponse): WsOut.ChatCommandResponse

    @Mapping(target = "timestamp", expression = "java(AdditionalFunctions.Companion.toProtoTimestamp(msg.getTimestamp()))")
    @Mapping(target = "messageId", expression = "java(msg.getMessageId().toString())")
    fun toGetChatMessagesResponse(msg: Message): GetChatMessagesResponse

}