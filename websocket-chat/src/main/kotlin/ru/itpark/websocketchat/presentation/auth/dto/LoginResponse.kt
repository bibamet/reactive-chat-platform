package ru.itpark.websocketchat.presentation.auth.dto

data class LoginResponse(
    val accessToken: String,
    val refreshToken: String,
)
