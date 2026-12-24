package ru.itpark.websocketchat.application.chat

import org.springframework.stereotype.Service
import ru.itpark.websocketchat.application.chat.mappers.ChatMapper
import ru.itpark.websocketchat.application.chat_participant.mappers.ChatParticipantMapper
import ru.itpark.websocketchat.domain.chat.dto.commands.CreateChatCommand
import ru.itpark.websocketchat.domain.chat.dto.responses.ChatResponse
import ru.itpark.websocketchat.domain.chat_participant.ChatParticipant
import ru.itpark.websocketchat.infrastructure.repo.ChatParticipantRepo
import ru.itpark.websocketchat.infrastructure.repo.ChatRepo

@Service
class ChatService(
    private val chatMapper: ChatMapper,
    private val chatParticipantMapper: ChatParticipantMapper,
    private val chatRepo: ChatRepo,
    private val chatParticipantRepo: ChatParticipantRepo
) {

    suspend fun createChat(newChat: CreateChatCommand): ChatResponse {
        val chat = chatMapper.toEntity(newChat)

        val savedChat = chatRepo.save(chat)

        val distinctParticipants = (newChat.participants + newChat.createdBy).distinct()
            .map {
                ChatParticipant(
                    chatId = savedChat.id!!,
                    userId = it,
                    roleInChat = if (it == newChat.createdBy) "ADMIN" else "USER"
                )
            }

        chatParticipantRepo.saveAll(distinctParticipants)

        return chatMapper.toChatResponse(savedChat)
            .copy(participants = distinctParticipants.map {
                chatParticipantMapper.toChatParticipantResponse(it)
            })
    }

    suspend fun getChatsByUserId(userId: Long): List<ChatResponse> {

        val foundedParticipants = chatParticipantRepo.findByUserId(userId)

        return foundedParticipants.mapNotNull {

            val chat = chatRepo.findById(it.chatId) ?: return@mapNotNull null
            val allParticipants = chatParticipantRepo.findByChatId(chat.id!!)

            ChatResponse(
                id = chat.id,
                title = chat.title,
                createdBy = chat.createdBy,
                createdAt = chat.createdAt,
                participants = allParticipants.map {
                    chatParticipantMapper.toChatParticipantResponse(it)
                }
            )

        }

    }

    suspend fun getChatById(chatId: Long): ChatResponse? {
//        TODO(): написать получение информации о чате по id
        val foundChat = chatRepo.findById(chatId)
        return if (foundChat != null) chatMapper.toChatResponse(foundChat) else null
    }

}