package ru.itpark.oauth2loginkeycloak.infrastructure.redis

import org.springframework.security.oauth2.client.OAuth2AuthorizationContext
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientProviderBuilder
import org.springframework.stereotype.Component
import reactor.core.publisher.Mono

@Component
class RefreshTokenAwareProvider(
    private val service: RefreshTokenBlacklistService
) : ReactiveOAuth2AuthorizedClientProvider {

    private val delegate = ReactiveOAuth2AuthorizedClientProviderBuilder.builder()
        .refreshToken()
        .build()

    override fun authorize(context: OAuth2AuthorizationContext?): Mono<OAuth2AuthorizedClient> {

        val registrationId = context?.clientRegistration?.registrationId ?: return Mono.empty()
        val principal = context.principal.name ?: return Mono.empty()
        val tokenValue = context.authorizedClient?.refreshToken?.tokenValue ?: return Mono.empty()

        return service.isBlacklisted(registrationId, principal, tokenValue)
            .flatMap { isBlacklisted ->
                if (isBlacklisted) return@flatMap Mono.empty() else delegate.authorize(context)
            }

    }
}