package ru.itpark.oauth2loginkeycloak.infrastructure.repo

import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.reactive.ReactiveCrudRepository
import org.springframework.stereotype.Repository
import reactor.core.publisher.Mono
import ru.itpark.oauth2loginkeycloak.domain.message.MessageSentEvent
import java.time.Instant
import java.util.*

@Repository
interface MessageRepo : ReactiveCrudRepository<MessageSentEvent, UUID> {

    @Query(
        value = """insert into message_sent_event (message_id, event_version, event_type, chat_id, sender_id, text, created_at)
                    VALUES (:message_id, :eventVersion, :eventType, :chatId, :senderId, :text, :createdAt)
                    on conflict (message_id) do nothing 
            """
    )
    fun insertIgnore(
        message_id: UUID,
        chatId: Long,
        senderId: Long,
        text: String,
        createdAt: Instant,
        eventType: String,
        eventVersion: Int,
    ): Mono<Void>
}