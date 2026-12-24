package ru.itpark.websocketchat.infrastructure.repo

import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import ru.itpark.websocketchat.domain.chat_participant.ChatParticipant

@Repository
interface ChatParticipantRepo: CoroutineCrudRepository<ChatParticipant, Long> {
    suspend fun findByChatId(chatId: Long): List<ChatParticipant>
    suspend fun findByUserId(userId: Long): List<ChatParticipant>
    suspend fun existsByUserIdAndChatId(userId: Long, chatId: Long): Boolean
}