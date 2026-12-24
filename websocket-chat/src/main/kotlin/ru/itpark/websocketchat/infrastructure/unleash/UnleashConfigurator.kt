package ru.itpark.websocketchat.infrastructure.unleash

import io.getunleash.DefaultUnleash
import io.getunleash.Unleash
import io.getunleash.util.UnleashConfig
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.util.UUID

@Configuration
class UnleashConfigurator(
    @Value("\${app.unleash.api-key}")
    private val apiKey: String,
    @Value("\${app.unleash.api-url}")
    private val apiUrl: String
) {

    @Bean
    fun unleashConfig() : Unleash {

        val config = UnleashConfig.builder()
            .appName("Unleash")
            .instanceId(UUID.randomUUID().toString())
            .unleashAPI(apiUrl)
            .apiKey(apiKey)
            .build()

        return DefaultUnleash(config)

    }

}