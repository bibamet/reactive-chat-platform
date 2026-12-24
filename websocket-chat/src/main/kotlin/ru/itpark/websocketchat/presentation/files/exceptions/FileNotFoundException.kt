package ru.itpark.websocketchat.presentation.files.exceptions

data class FileNotFoundException(
    override val message: String
) : RuntimeException() {}
