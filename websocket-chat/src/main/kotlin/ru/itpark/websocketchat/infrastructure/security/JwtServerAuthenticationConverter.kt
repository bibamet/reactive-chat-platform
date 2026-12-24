package ru.itpark.websocketchat.infrastructure.security

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.web.server.authentication.ServerAuthenticationConverter
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono

@Component
class JwtServerAuthenticationConverter: ServerAuthenticationConverter {
    override fun convert(exchange: ServerWebExchange?): Mono<Authentication> {

        val authorizationHeader = exchange?.request?.headers?.getFirst("Authorization")
        val prefix = "Bearer "

        return if (authorizationHeader != null && authorizationHeader.startsWith(prefix)) {
            val token = authorizationHeader.substringAfter(prefix)
            Mono.just(UsernamePasswordAuthenticationToken(token, token))
        } else Mono.empty()

    }
}