package ru.itpark.oauth2loginkeycloak.infrastructure.redis

import org.springframework.data.redis.core.ReactiveRedisOperations
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import ru.itpark.oauth2loginkeycloak.domain.appuser.AppUser
import java.time.Duration

@Service
class UserCache(
    private val redis: ReactiveRedisOperations<String, AppUser>,
    private val redisKeyFactory: RedisKeyFactory
) {

    private fun key(clientRegistrationId: String, sub: String) =
        redisKeyFactory.appUserCacheKey(clientRegistrationId, sub)

    fun put(clientRegistrationId: String, sub: String, user: AppUser, duration: Duration = Duration.ofMinutes(10L)): Mono<Boolean> {
        return redis.opsForValue().set(key(clientRegistrationId, sub), user, duration)
    }

    fun get(clientRegistrationId: String, sub: String): Mono<AppUser> =
        redis.opsForValue().get(key(clientRegistrationId, sub))

    fun evict(clientRegistrationId: String, sub: String): Mono<Boolean> =
        redis.opsForValue().delete(key(clientRegistrationId, sub))


}