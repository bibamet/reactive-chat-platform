package ru.itpark.oauth2loginkeycloak.infrastructure.redis.dto

import java.time.Instant

data class OidcSessionEntry(
    val sessionId: String,
    val authorities: Set<String>,
    val principalClaims: Map<String, Any>,
    val idToken: String,
    val idTokenClaims: Map<String, Any>,
    val idTokenExpiration: Instant?,
    val idTokenIssuedAt: Instant?,
    val sub: String,
    val sid: String?,
    val issuer: String,
)
