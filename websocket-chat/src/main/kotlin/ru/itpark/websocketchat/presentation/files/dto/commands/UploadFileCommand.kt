package ru.itpark.websocketchat.presentation.files.dto.commands

import org.springframework.http.codec.multipart.FilePart

data class UploadFileCommand(
    val chatId: Long,
    val messageId: Long,
    val file: FilePart,
)