package ru.itpark.websocketchat.presentation.files.dto.responses

data class UploadFileResponse(
    val chatId: Long,
    val userId: Long,
    val messageId: Long,
    val bucket: String,
    val originalFilename: String,
    val objectKey: String,
    val contentType: String,
    val size: Long,
)