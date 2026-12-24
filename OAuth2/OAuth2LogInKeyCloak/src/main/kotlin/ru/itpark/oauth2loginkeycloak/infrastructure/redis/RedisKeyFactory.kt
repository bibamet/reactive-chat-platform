package ru.itpark.oauth2loginkeycloak.infrastructure.redis

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

@Component
class RedisKeyFactory(
    @Value("\${spring.session.redis.namespace}") val namespace: String
) {

    fun oidcSession(sessionId: String) : String =
        "$namespace:oidc:sessions:$sessionId"

    fun oidcIndexBySid(issuer: String, sid: String): String =
        "$namespace:oidc:sessions:sid:$issuer:$sid"

    fun oidcIndexBySub(issuer: String, sub: String): String =
        "$namespace:oidc:sessions:sub:$issuer:$sub"

    fun blacklistRefresh(registrationId: String, principal: String, tokenValue: String): String =
        "$namespace:blacklist:refresh:$registrationId:$principal:$tokenValue"

    fun appUserCacheKey(clientRegistrationId: String, sub: String) =
        "$namespace:user:$clientRegistrationId:$sub"

}