package ru.itpark.websocketchat.presentation.user.dto.commands

data class CreateUserCommand(
    val username: String,
    val password: String,
)
