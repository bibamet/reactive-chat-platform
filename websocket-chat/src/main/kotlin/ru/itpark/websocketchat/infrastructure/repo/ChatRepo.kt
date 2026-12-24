package ru.itpark.websocketchat.infrastructure.repo

import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import ru.itpark.websocketchat.domain.chat.Chat

@Repository
interface ChatRepo: CoroutineCrudRepository<Chat, Long> {
}