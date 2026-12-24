package ru.itpark.websocketchat.infrastructure.security

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder

@Configuration
class DecoderConfig {

    @Value("\${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    private var issuerUri: String? = null

    @Bean
    fun decoder(): NimbusJwtDecoder = NimbusJwtDecoder.withIssuerLocation(issuerUri).build()

}