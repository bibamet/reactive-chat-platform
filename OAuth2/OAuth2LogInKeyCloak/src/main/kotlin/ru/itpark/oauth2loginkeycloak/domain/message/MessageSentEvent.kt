package ru.itpark.oauth2loginkeycloak.domain.message

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table
import java.time.Instant
import java.util.UUID

@Table("message_sent_event")
class MessageSentEvent(
    @Id
    @Column("id")
    val id: Long? = null,
    @Column("event_version")
    val eventVersion: Int = 1,
    @Column("event_type")
    val eventType: String = "ChatMessageSent",
    @Column("chat_id")
    val chatId: Long,
    @Column("sender_id")
    val senderId: Long,
    @Column("text")
    val text: String,
    @Column("created_at")
    val createdAt: Instant = Instant.now(),
    @Column("message_id")
    val message_id: UUID? = UUID.randomUUID()
) {
}