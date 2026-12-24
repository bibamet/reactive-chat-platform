package ru.itpark.websocketchat.domain.chat_participant

import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table
import java.sql.Timestamp

@Table("chat_participant")
class ChatParticipant(
    @Column("chat_id")
    val chatId: Long,
    @Column("user_id")
    val userId: Long,
    @Column("joined_at")
    val joinedAt: Timestamp = Timestamp(System.currentTimeMillis()),
    @Column("role_in_chat")
    val roleInChat: String
)