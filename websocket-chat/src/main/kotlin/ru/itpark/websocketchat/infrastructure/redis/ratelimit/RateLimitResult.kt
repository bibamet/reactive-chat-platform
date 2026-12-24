package ru.itpark.websocketchat.infrastructure.redis.ratelimit

import java.time.Duration

data class RateLimitResult(
    val allowed: Boolean,
    val remaining: Long,
    val retryAfter: Duration?
)
