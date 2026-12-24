package ru.itpark.oauth2loginkeycloak.infrastructure.security

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder

@Configuration
class DecoderConfig {

    @Value("\${spring.security.oauth2.client.provider.keycloak-oidc.issuer-uri}")
    private var issuerUri: String? = null

    @Bean
    fun decoder(): NimbusReactiveJwtDecoder = NimbusReactiveJwtDecoder.withIssuerLocation(issuerUri).build()

}