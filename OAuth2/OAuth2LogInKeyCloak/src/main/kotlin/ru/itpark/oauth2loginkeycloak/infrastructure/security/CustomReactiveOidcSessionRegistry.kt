package ru.itpark.oauth2loginkeycloak.infrastructure.security

import org.springframework.beans.factory.annotation.Value
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.security.oauth2.client.oidc.authentication.logout.OidcLogoutToken
import org.springframework.security.oauth2.client.oidc.server.session.ReactiveOidcSessionRegistry
import org.springframework.security.oauth2.client.oidc.session.OidcSessionInformation
import org.springframework.stereotype.Component
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import ru.itpark.oauth2loginkeycloak.infrastructure.redis.RedisKeyFactory
import ru.itpark.oauth2loginkeycloak.infrastructure.redis.dto.OidcSessionEntry
import ru.itpark.oauth2loginkeycloak.infrastructure.redis.dto.OidcSessionMapper
import java.time.Duration

@Component
class CustomReactiveOidcSessionRegistry(
    val mapper: OidcSessionMapper,
    val redisTemplate: ReactiveRedisTemplate<String, OidcSessionEntry>,
    val redis: ReactiveRedisTemplate<String, String>,
    val keyFactory: RedisKeyFactory,
    @Value("\${app.redis.ttl.oidc-session-seconds:43200}") private val ttlSec: Long,
) : ReactiveOidcSessionRegistry {
    override fun saveSessionInformation(info: OidcSessionInformation): Mono<Void> {

//        if (info.principal.)

        val key = keyFactory.oidcSession(info.sessionId)
        val sidKey = keyFactory.oidcIndexBySid(
            info.principal.issuer.toString(),
            info.principal.claims["sid"] as String? ?: info.sessionId
        )
        val subKey = keyFactory.oidcIndexBySub(info.principal.issuer.toString(), info.principal.subject)

        val oldSessionIds = Flux.merge(
            redis.opsForSet().members(sidKey),
            redis.opsForSet().members(subKey)
        ).distinct()

        val cleanUpOldSessions = oldSessionIds.flatMap { sessionId ->
            removeSessionInformation(sessionId)
        }.then()

        return cleanUpOldSessions.then(
            redisTemplate.opsForValue()
                .set(key, mapper.toEntry(info), Duration.ofSeconds(ttlSec))
                .then(redis.opsForSet().add(sidKey, info.sessionId))
                .then(redis.opsForSet().add(subKey, info.sessionId))
                .then()
        )

    }

    override fun removeSessionInformation(clientSessionId: String): Mono<OidcSessionInformation> {

        val oidcSessionKey = keyFactory.oidcSession(clientSessionId)

        return redisTemplate.opsForValue().get(oidcSessionKey)
            .flatMap { record ->

                val operations = mutableListOf<Mono<Long>>()

                val info = mapper.fromEntry(record)
                val issuer = info.principal.issuer.toString()

                operations += record.sid?.let { sid ->

                    val oidcIndexBySid = keyFactory.oidcIndexBySid(issuer, sid)
                    redis.opsForSet().remove(oidcIndexBySid, clientSessionId)
                        .flatMap {
                            redis.opsForSet().members(oidcIndexBySid).count()
                                .map { count ->
                                    if (count == 0L) redis.opsForSet().delete(oidcIndexBySid)
                                    count
                                }
                        }

                } ?: Mono.empty()

                operations += record.sub.let { sub ->
                    val oidcIndexBySub = keyFactory.oidcIndexBySub(issuer, sub)
                    redis.opsForSet().remove(oidcIndexBySub, clientSessionId)
                        .flatMap {
                            redis.opsForSet().members(oidcIndexBySub).count()
                                .map { count ->
                                    if (count == 0L) redis.opsForSet().delete(oidcIndexBySub)
                                    count
                                }
                        }

                }

                Flux.concat(operations).then(redisTemplate.delete(oidcSessionKey)).thenReturn(info)

            }

    }

    override fun removeSessionInformation(logoutToken: OidcLogoutToken?): Flux<OidcSessionInformation> {

        val sid = logoutToken?.sessionId
        val issuer = logoutToken?.issuer.toString()
        val subject = logoutToken?.subject

        val sidSessions = sid?.let {
            val sidIndexKey = keyFactory.oidcIndexBySid(issuer, it)
            redis.opsForSet().members(sidIndexKey)
        }

        val subSessions = subject?.let {
            val subIndexKey = keyFactory.oidcIndexBySub(issuer, it)
            redis.opsForSet().members(subIndexKey)
        }

        return Flux.merge(subSessions, sidSessions)
            .distinct()
            .flatMap { sessionId ->
                removeSessionInformation(sessionId)
            }

    }

    fun getSessionInformation(sessionId: String): Mono<OidcSessionInformation> {

        val key = keyFactory.oidcSession(sessionId)
        return redisTemplate.opsForValue()
            .get(key)
            .map { entry ->
                mapper.fromEntry(entry)
            }
            .switchIfEmpty(Mono.empty())

    }

}