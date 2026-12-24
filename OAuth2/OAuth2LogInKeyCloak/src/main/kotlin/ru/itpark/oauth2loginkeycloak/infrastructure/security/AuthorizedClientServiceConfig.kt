package ru.itpark.oauth2loginkeycloak.infrastructure.security

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.security.oauth2.client.R2dbcReactiveOAuth2AuthorizedClientService
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientService
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository

@Configuration
class AuthorizedClientServiceConfig(
    private val registrations: ReactiveClientRegistrationRepository,
    private val client: DatabaseClient
) {

    @Bean
    fun authorizedClientService(): ReactiveOAuth2AuthorizedClientService {
            return R2dbcReactiveOAuth2AuthorizedClientService(client, registrations)
    }

}