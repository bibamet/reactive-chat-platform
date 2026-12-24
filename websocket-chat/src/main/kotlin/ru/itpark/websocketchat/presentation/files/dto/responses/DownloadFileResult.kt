package ru.itpark.websocketchat.presentation.files.dto.responses

import java.io.InputStream

data class DownloadFileResult(
    val stream: InputStream,
    val originalFilename: String,
    val contentType: String,
    val size: Long,
)
