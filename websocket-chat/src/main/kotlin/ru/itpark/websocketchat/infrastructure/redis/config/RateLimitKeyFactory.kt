package ru.itpark.websocketchat.infrastructure.redis.config

object RateLimitKeyFactory {
    fun getChatMessagesKey(userId: Long) = "rate:chat-messages:user:$userId"
    fun getFileUploadKey(userId: Long) = "rate:file-upload:user:$userId"
}