package ru.itpark.websocketchat.infrastructure.redis.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.io.ClassPathResource
import org.springframework.data.redis.core.script.RedisScript

@Configuration
class RedisRateLimitScriptConfig {

    @Bean
    fun fixedWindowRateLimitScript(): RedisScript<List<*>> {

        val script = ClassPathResource("/redis/scripts/fixed-window-rate-limit.lua")
        return RedisScript
            .of<List<*>>(
                script,
                List::class.java
            )

    }

}