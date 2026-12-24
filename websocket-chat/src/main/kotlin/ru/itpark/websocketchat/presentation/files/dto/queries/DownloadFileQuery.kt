package ru.itpark.websocketchat.presentation.files.dto.queries

data class DownloadFileQuery(
    val objectKey: String,
    val bucketName: String,
) {
}