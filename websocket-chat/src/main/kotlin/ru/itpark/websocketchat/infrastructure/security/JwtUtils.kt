package ru.itpark.websocketchat.infrastructure.security

import io.jsonwebtoken.Claims
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.jsonwebtoken.jackson.io.JacksonDeserializer
import org.springframework.stereotype.Component
import ru.itpark.websocketchat.domain.user.User
import ru.itpark.websocketchat.presentation.user.dto.responses.UserResponse
import java.security.PrivateKey
import java.security.PublicKey
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.*

@Component
class JwtUtils(
    private val publicKey: PublicKey,
    private val privateKey: PrivateKey
) {

    fun isValidToken(authToken: String): Boolean {
        return try {
            getClaims(authToken)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun getClaims(accessToken: String): Claims {

        return Jwts.parserBuilder()
            .setSigningKey(publicKey)
            .deserializeJsonWith(JacksonDeserializer(mapOf()))
            .build()
            .parseClaimsJws(accessToken)
            .body

    }

    fun generateAccessToken(user: UserResponse): String {

        val now = ZonedDateTime.now().toLocalDateTime()
        val issuedAt = Date.from(now.atZone(ZoneId.systemDefault()).toInstant())
        val expiresAt = Date.from(now.plusMinutes(300).atZone(ZoneId.systemDefault()).toInstant())

        return Jwts
            .builder()
            .setSubject(user.username)
            .setIssuedAt(issuedAt)
            .setExpiration(expiresAt)
            .claim("roles", user.authorities)
            .signWith(privateKey, SignatureAlgorithm.RS256)
            .compact()


    }

    fun generateRefreshToken(user: UserResponse): String {

        val now = ZonedDateTime.now().toLocalDateTime()
        val refreshExpiresAt = Date.from(now.plusHours(6).atZone(ZoneId.systemDefault()).toInstant())

        return Jwts
            .builder()
            .setSubject(user.username)
            .setExpiration(refreshExpiresAt)
            .signWith(privateKey, SignatureAlgorithm.RS256)
            .compact()
    }

}
