package ru.itpark.websocketchat.application.chat.mappers

import org.mapstruct.Mapper
import org.mapstruct.Mapping
import ru.itpark.websocketchat.domain.chat.Chat
import ru.itpark.websocketchat.domain.chat.dto.commands.CreateChatCommand
import ru.itpark.websocketchat.domain.chat.dto.responses.ChatResponse

@Mapper(componentModel = "spring")
interface ChatMapper {

    @Mapping(target = "participants", ignore = true)
    fun toChatResponse(chat: Chat): ChatResponse
    fun toEntity(createChatCommand: CreateChatCommand): Chat

}