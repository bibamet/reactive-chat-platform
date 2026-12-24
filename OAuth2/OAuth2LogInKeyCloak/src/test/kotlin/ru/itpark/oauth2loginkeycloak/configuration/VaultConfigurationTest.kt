package ru.itpark.oauth2loginkeycloak.configuration

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor
import org.springframework.core.env.StandardEnvironment

class VaultConfigurationTest {

    @Test
    fun `test profile should disable Vault and exclude Vault import`() {
        val environment = StandardEnvironment()

        environment.setActiveProfiles("test")

        ConfigDataEnvironmentPostProcessor.applyTo(environment)

        assertEquals(
            "false",
            environment.getProperty("spring.cloud.vault.enabled")
        )

        assertNull(
            environment.getProperty("spring.config.import")
        )

        assertEquals(
            "OAuth2LogInKeyCloak",
            environment.getProperty("spring.application.name")
        )
    }
}