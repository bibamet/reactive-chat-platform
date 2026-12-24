package ru.itpark.oauth2loginkeycloak.infrastructure.redis

import com.fasterxml.jackson.annotation.JsonTypeInfo
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import org.springframework.beans.factory.annotation.Value
import org.springframework.cache.annotation.EnableCaching
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer
import org.springframework.data.redis.serializer.RedisSerializationContext.newSerializationContext
import org.springframework.data.redis.serializer.StringRedisSerializer
import org.springframework.security.jackson2.SecurityJackson2Modules
import org.springframework.session.data.redis.config.annotation.web.server.EnableRedisWebSession
import ru.itpark.oauth2loginkeycloak.domain.appuser.AppUser
import ru.itpark.oauth2loginkeycloak.infrastructure.redis.dto.OidcSessionEntry

@Configuration
@EnableCaching
@EnableRedisWebSession
class RedisConfig(
    @Value("\${spring.data.redis.host}") private val host: String,
    @Value("\${spring.data.redis.port}") private val port: Int,
    val objectMapper: ObjectMapper,
) {

    @Bean("redis")
    fun reactiveRedisTemplate(redisConnectionFactory: ReactiveRedisConnectionFactory): ReactiveRedisTemplate<String, String> {

        val keySerializer = StringRedisSerializer()
        val valueSerializer = StringRedisSerializer()

        val redisTemplate = newSerializationContext<String, String>(keySerializer)
            .value(valueSerializer)
            .build()

        return ReactiveRedisTemplate(redisConnectionFactory, redisTemplate)

    }

    @Bean
    fun sessionReactiveRedisTemplate(redisConnectionFactory: ReactiveRedisConnectionFactory): ReactiveRedisTemplate<String, OidcSessionEntry> {

        val mapper = customObjectMapper()

        val keySerializer = StringRedisSerializer()
        val valueSerializer = Jackson2JsonRedisSerializer(mapper, OidcSessionEntry::class.java)

        val context = newSerializationContext<String, OidcSessionEntry>(keySerializer)
            .value(valueSerializer)
            .build()

        return ReactiveRedisTemplate(redisConnectionFactory, context)

    }

    @Bean
    fun appUserReactiveRedisTemplate(redisConnectionFactory: ReactiveRedisConnectionFactory): ReactiveRedisTemplate<String, AppUser> {
        val mapper = customObjectMapper()

        val keySerializer = StringRedisSerializer()
        val valueSeializer = Jackson2JsonRedisSerializer(mapper, AppUser::class.java)

        val context = newSerializationContext<String, AppUser>(keySerializer)
            .value(valueSeializer)
            .build()

        return ReactiveRedisTemplate(redisConnectionFactory, context)

    }

    @Bean
    fun reactiveRedisConnectionFactory(): ReactiveRedisConnectionFactory = LettuceConnectionFactory(host, port)

    private fun customObjectMapper(): ObjectMapper {

        val ptv = BasicPolymorphicTypeValidator.builder()
            .allowIfSubType("org.springframework.security.oauth2.core.oidc")
            .allowIfSubType("org.springframework.security.oauth2.client.oidc")
            .allowIfSubType("org.springframework.security.core")
            .allowIfSubType("org.springframework.security.authentication")
            .allowIfSubType("java.util")
            .allowIfSubType("java.time")
            .allowIfSubType("kotlin") // опционально
            .allowIfSubType("java.net")
            .build()

        val mapper = objectMapper.copy()
            .registerModule(JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .apply {
                // миксины для security-классов
                SecurityJackson2Modules
                    .getModules(this@RedisConfig.javaClass.classLoader)
                    .forEach(this::registerModule)

                // КЛЮЧЕВОЕ: включаем полиморфную типизацию,
                // чтобы в JSON писался @class и можно было создать нужные типы
                activateDefaultTyping(ptv, ObjectMapper.DefaultTyping.NON_FINAL, JsonTypeInfo.As.PROPERTY)
            }
        return mapper
    }

}