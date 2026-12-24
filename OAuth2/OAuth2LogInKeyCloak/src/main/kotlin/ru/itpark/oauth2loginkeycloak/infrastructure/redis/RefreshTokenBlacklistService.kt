package ru.itpark.oauth2loginkeycloak.infrastructure.redis

import org.springframework.beans.factory.annotation.Value
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import java.time.Duration

@Service
class RefreshTokenBlacklistService(
    private val redis: ReactiveRedisTemplate<String, String>,
    private val redisKeyFactory: RedisKeyFactory,
    @Value("\${app.redis.ttl.blacklist-seconds:2592000}")
    private val ttl: Long,
) {

    fun addToBlacklist(registrationId: String, principal: String, tokenValue: String): Mono<Boolean> {

        val key = redisKeyFactory.blacklistRefresh(registrationId, principal, tokenValue)
        return redis.opsForValue().set(key, "1", Duration.ofSeconds(ttl))

    }

    fun isBlacklisted(registrationId: String, principal: String, tokenValue: String): Mono<Boolean> {

        val key = redisKeyFactory.blacklistRefresh(registrationId, principal, tokenValue)
        return redis.hasKey(key)

    }

}