package ru.itpark.websocketchat.domain.files.enums

enum class FileStatus(
    private val value: String,
) {
    PENDING("PENDING"),
    UPLOADED("UPLOADED"),
    FAILED("FAILED"),
}