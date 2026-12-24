package ru.itpark.websocketchat.infrastructure.security

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.security.authentication.ReactiveAuthenticationManager
import org.springframework.security.config.annotation.method.configuration.EnableReactiveMethodSecurity
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity
import org.springframework.security.config.web.server.SecurityWebFiltersOrder
import org.springframework.security.config.web.server.ServerHttpSecurity
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter
import org.springframework.security.web.server.SecurityWebFilterChain
import org.springframework.security.web.server.authentication.AuthenticationWebFilter
import org.springframework.security.web.server.authentication.ServerAuthenticationConverter
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository
import org.springframework.security.web.server.util.matcher.PathPatternParserServerWebExchangeMatcher

@Configuration
@EnableWebFluxSecurity
@EnableReactiveMethodSecurity
class SecurityConfiguration(
    @Qualifier("jwtServerAuthenticationConverter")
    private val jwtConverter: ServerAuthenticationConverter,
    @Qualifier("wsJwtServerAuthenticationConverter")
    private val wsJwtConverter: ServerAuthenticationConverter,
    private val jwtManager: ReactiveAuthenticationManager
) {

    @Bean
    @Order(0)
    fun wsSecurityFilterChain(http: ServerHttpSecurity): SecurityWebFilterChain {

        val webFilter = AuthenticationWebFilter(jwtManager).apply {
            setServerAuthenticationConverter(wsJwtConverter)
        }

        return http
            .securityMatcher(PathPatternParserServerWebExchangeMatcher("/ws/chat**"))
            .formLogin { it.disable() }
            .httpBasic { it.disable() }
            .cors { it.disable() }
            .csrf { it.disable() }
            .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
            .authorizeExchange { it.anyExchange().authenticated() }
            .addFilterAt(webFilter, SecurityWebFiltersOrder.AUTHENTICATION)
            .build()

    }

    @Bean
    @Order(1)
    fun securityWebFilterChain(http: ServerHttpSecurity): SecurityWebFilterChain {

//        val webFilter = AuthenticationWebFilter(jwtManager).apply {
//            setServerAuthenticationConverter(jwtConverter)
//        }

        return http
            .formLogin { it.disable() }
            .httpBasic { it.disable() }
            .cors { it.disable() }
            .csrf { it.disable() }
            .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
            .authorizeExchange {
                it.pathMatchers("/actuator/health", "/actuator/health/**").permitAll()
                it.pathMatchers("/users/**", "/auth/**").permitAll()
                    .pathMatchers("/ws/**").permitAll()
                    .pathMatchers("/test/**").permitAll()
                    .anyExchange().authenticated()
            }
            .oauth2ResourceServer {
                it.jwt { spec ->
                    spec.jwtAuthenticationConverter(reactiveAuthenticationConverter())
                }
            }
//            .addFilterAt(webFilter, SecurityWebFiltersOrder.AUTHENTICATION)
            .build()

    }

    @Bean
    fun reactiveAuthenticationConverter() : ReactiveJwtAuthenticationConverterAdapter {
        val delegate = JwtAuthConverter()
        return ReactiveJwtAuthenticationConverterAdapter(delegate)
    }

}