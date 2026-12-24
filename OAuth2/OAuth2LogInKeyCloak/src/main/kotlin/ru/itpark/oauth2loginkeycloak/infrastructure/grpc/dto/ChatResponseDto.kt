package ru.itpark.oauth2loginkeycloak.infrastructure.grpc.dto

import com.google.protobuf.Timestamp
import java.time.Instant
import java.time.Instant.ofEpochSecond

data class ChatResponseDto(
    val id: Long,
    val title: String,
    val createdBy: Long,
    val createdAt: Instant?
)

fun Timestamp?.toInstant(): Instant? = this?.let { Instant.ofEpochSecond(it.seconds, it.nanos.toLong()) }
