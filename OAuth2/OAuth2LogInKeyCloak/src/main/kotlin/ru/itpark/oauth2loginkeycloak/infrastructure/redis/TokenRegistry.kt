package ru.itpark.oauth2loginkeycloak.infrastructure.redis

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import reactor.kotlin.core.publisher.switchIfEmpty
import java.time.Duration
import java.util.*

@Service
class TokenRegistry(
//    @Qualifier("redis")
    private val redis: ReactiveRedisTemplate<String, String>,
    @Value("\${app.refresh-key-store}") private val refreshKey: String,
    @Value("\${app.blacklist-key-store}") private val blacklistKey: String,
) {

    fun getRefreshKey(sub: String, clientId: String): String = "$refreshKey:$sub:$clientId"
    fun getBlacklistKey(jti: String): String = "$blacklistKey:$jti"

    fun storeRefresh(sub: String, refreshToken: String, clientId: String, ttl: Duration = Duration.ofMinutes(60)): Mono<Boolean> =
        redis.opsForValue().set(getRefreshKey(sub, clientId), refreshToken, ttl)

    fun getRefresh(sub: String, clientId: String): Mono<String> =
        redis.opsForValue().get(getRefreshKey(sub, clientId))

    fun revokeRefresh(sub: String, clientId: String): Mono<Boolean> =
        redis.opsForValue().delete(getRefreshKey(sub, clientId))

    fun setBlackListKey(jti: String, ttl: Duration = Duration.ofMinutes(10)): Mono<Boolean> =
        redis.opsForValue().set(getBlacklistKey(jti), "1", ttl)

    fun isInBlacklist(jti: String): Mono<Boolean> =
        redis.opsForValue().get(getBlacklistKey(jti))
            .map { found -> Objects.equals("1", found) }
            .defaultIfEmpty(false)
}