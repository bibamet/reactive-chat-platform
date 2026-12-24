package ru.itpark.websocketchat.domain.message

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table
import java.time.Instant
import java.util.*

@Table("messages")
class Message(
    @Id
    val id: Long? = null,
    @Column("chat_id")
    val chatId: Long,
    @Column("sender_id")
    val senderId: Long,
    val text: String,
    @Column("created_at")
    val timestamp: Instant = Instant.now(),
    @Column("message_id")
    val messageId: UUID = UUID.randomUUID(),

    )
