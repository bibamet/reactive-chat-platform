package ru.itpark.websocketchat.infrastructure.redis.ratelimit

import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.ReactiveStringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import java.time.Duration

@Service
class LuaRedisRateLimiter(
    private val redisTemplate: ReactiveStringRedisTemplate,
    private val script: RedisScript<List<*>>,
) : RedisRateLimiter {

    private final val logger = LoggerFactory.getLogger(LuaRedisRateLimiter::class.java)

    override fun tryAcquire(
        key: String,
        limit: Long,
        window: Duration,
    ): Mono<RateLimitResult> {

        return redisTemplate.execute<List<*>>(
            script,
            listOf(key),
            listOf<String>(limit.toString(), window.toMillis().toString())
        ).next().map { result ->
            val allowed = (result[0] as Number).toLong() == 1L
            val current = (result[1] as Number).toLong()
            val ttl = (result[2] as Number).toLong()

            RateLimitResult(
                allowed = allowed,
                remaining = if (allowed) (limit - current).coerceAtLeast(0) else 0,
                retryAfter = if (allowed) null else Duration.ofMillis(ttl),
            )

        }

    }
}