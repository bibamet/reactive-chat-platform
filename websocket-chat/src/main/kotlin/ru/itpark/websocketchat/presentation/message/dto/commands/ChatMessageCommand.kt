package ru.itpark.websocketchat.presentation.message.dto.commands

import java.util.*

data class ChatMessageCommand(
    val chatId: Long,
    val senderId: Long,
    val text: String,
)
