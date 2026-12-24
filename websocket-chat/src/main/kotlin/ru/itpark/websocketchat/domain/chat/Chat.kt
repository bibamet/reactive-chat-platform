package ru.itpark.websocketchat.domain.chat

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table
import java.sql.Timestamp

@Table("chats")
class Chat(
    @Id
    val id: Long? = null,
    val title: String,
    @Column("created_by")
    val createdBy: Long,
    @Column("created_at")
    val createdAt: Timestamp = Timestamp(System.currentTimeMillis())
)