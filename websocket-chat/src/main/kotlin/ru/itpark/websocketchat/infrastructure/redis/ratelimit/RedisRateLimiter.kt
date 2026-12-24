package ru.itpark.websocketchat.infrastructure.redis.ratelimit

import reactor.core.publisher.Mono
import java.time.Duration

interface RedisRateLimiter {

    fun tryAcquire(
        key: String,
        limit: Long,
        window: Duration,
    ): Mono<RateLimitResult>

}