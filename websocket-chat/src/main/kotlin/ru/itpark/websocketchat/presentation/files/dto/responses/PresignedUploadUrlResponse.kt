package ru.itpark.websocketchat.presentation.files.dto.responses

class PresignedUploadUrlResponse(
    val bucket: String,
    val fileId: Long,
    val objectKey: String,
    val uploadUrl: String,
    val expiresInSeconds: Long,
) {
}