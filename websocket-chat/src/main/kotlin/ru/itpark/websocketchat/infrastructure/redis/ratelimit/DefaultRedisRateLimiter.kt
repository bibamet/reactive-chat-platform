package ru.itpark.websocketchat.infrastructure.redis.ratelimit

import org.springframework.data.redis.core.ReactiveStringRedisTemplate
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import java.time.Duration

@Service
class DefaultRedisRateLimiter(
    val redisTemplate: ReactiveStringRedisTemplate,
) : RedisRateLimiter {

    override fun tryAcquire(
        key: String,
        limit: Long,
        window: Duration,
    ): Mono<RateLimitResult> {

        return redisTemplate
            .opsForValue()
            .setIfAbsent(key, "1", window)
            .flatMap { created ->
                if (created) Mono.just(getRateLimitResult(true, limit, 1, null))
                else {
                    redisTemplate
                        .opsForValue()
                        .increment(key)
                        .flatMap { currentValue ->
                            redisTemplate
                                .getExpire(key).map { ttl ->
                                    if (currentValue <= limit) getRateLimitResult(true, limit, currentValue, null)
                                    else getRateLimitResult(
                                        false,
                                        limit,
                                        limit,
                                        ttl.takeIf { !it.isNegative && !it.isZero })
                                }
                        }
                }
            }

    }

    private fun getRateLimitResult(
        allowed: Boolean,
        limit: Long,
        currentValue: Long,
        retryAfter: Duration?,
    ): RateLimitResult {
        return RateLimitResult(
            allowed,
            limit - currentValue,
            retryAfter
        )
    }
}