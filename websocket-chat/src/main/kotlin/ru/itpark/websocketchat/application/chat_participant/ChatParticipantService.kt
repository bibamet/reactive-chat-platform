package ru.itpark.websocketchat.application.chat_participant

import org.springframework.stereotype.Service
import ru.itpark.websocketchat.infrastructure.repo.ChatParticipantRepo

@Service
class ChatParticipantService(
    private val repo: ChatParticipantRepo,
) {
    suspend fun isUserInChat(userId: Long, chatId: Long): Boolean = repo.existsByUserIdAndChatId(userId, chatId)
}