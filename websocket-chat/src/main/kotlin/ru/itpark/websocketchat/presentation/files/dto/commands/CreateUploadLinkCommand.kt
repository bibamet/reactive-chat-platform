package ru.itpark.websocketchat.presentation.files.dto.commands

data class CreateUploadLinkCommand(
    val chatId: Long,
    val messageId: Long,
    val originalFilename: String,
    val contentType: String,
    val size: Long,
)