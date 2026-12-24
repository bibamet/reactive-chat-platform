package ru.itpark.websocketchat.domain.chat.dto.commands

data class CreateChatCommand(
    val title: String,
    val participants: List<Long>,
    val createdBy: Long
)
