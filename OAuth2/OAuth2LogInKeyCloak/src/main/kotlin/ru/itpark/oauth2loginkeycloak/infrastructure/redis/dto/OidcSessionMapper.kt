package ru.itpark.oauth2loginkeycloak.infrastructure.redis.dto

import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.client.oidc.session.OidcSessionInformation
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.OidcUserInfo
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.stereotype.Component

@Component
class OidcSessionMapper {

    fun toEntry(session: OidcSessionInformation): OidcSessionEntry {

        return OidcSessionEntry(
            sessionId = session.sessionId,
            principalClaims = session.principal.claims,
            sid = session.principal.claims["sid"]?.toString(),
            sub = session.principal.subject,
            issuer = session.principal.issuer.toString(),
            authorities = session.principal.authorities.map { it.authority }.toSet(),
            idToken = session.principal.idToken.tokenValue,
            idTokenExpiration = session.principal.idToken.expiresAt,
            idTokenIssuedAt = session.principal.idToken.issuedAt,
            idTokenClaims = session.principal.idToken.claims,
        )

    }

    fun fromEntry(session: OidcSessionEntry): OidcSessionInformation {

        val idToken = OidcIdToken.withTokenValue(session.idToken)
            .claims { it.putAll(session.idTokenClaims) }
            .issuedAt(session.idTokenIssuedAt)
            .expiresAt(session.idTokenExpiration)
            .issuer(session.issuer)
            .build()

        val info = OidcUserInfo(session.principalClaims)

        val user = DefaultOidcUser(session.authorities.map(::SimpleGrantedAuthority), idToken, info, "sub")

        return OidcSessionInformation(
            session.sessionId,
            mutableMapOf(),
            user
        )

    }

}