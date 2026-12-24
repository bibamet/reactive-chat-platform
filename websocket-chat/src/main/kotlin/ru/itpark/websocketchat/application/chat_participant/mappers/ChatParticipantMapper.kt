package ru.itpark.websocketchat.application.chat_participant.mappers

import org.mapstruct.Mapper
import ru.itpark.websocketchat.domain.chat_participant.ChatParticipant
import ru.itpark.websocketchat.domain.chat_participant.dto.responses.ChatParticipantResponse

@Mapper(componentModel = "spring")
interface ChatParticipantMapper {

    fun toChatParticipantResponse(chatParticipant: ChatParticipant): ChatParticipantResponse
    fun toListChatParticipantResponse(chatParticipantList: List<ChatParticipant>): List<ChatParticipantResponse>

}