package ru.itpark.oauth2loginkeycloak.application.message.service

import org.springframework.stereotype.Component
import reactor.core.publisher.Mono
import ru.itpark.oauth2loginkeycloak.domain.message.MessageSentEvent
import ru.itpark.oauth2loginkeycloak.infrastructure.repo.MessageRepo

@Component
class MessageService(
    private val messageRepo: MessageRepo,
) {
    fun upsertByMessageId(event: MessageSentEvent): Mono<Void> =
        messageRepo.insertIgnore(event.message_id!!,
            event.chatId,
            event.senderId,
            event.text,
            event.createdAt,
            event.eventType,
            event.eventVersion)
    fun save(message: MessageSentEvent): Mono<MessageSentEvent> = messageRepo.save(message)
}