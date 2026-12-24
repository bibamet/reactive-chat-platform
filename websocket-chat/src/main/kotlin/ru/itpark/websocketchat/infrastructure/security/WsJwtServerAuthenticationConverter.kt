package ru.itpark.websocketchat.infrastructure.security

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.web.server.authentication.ServerAuthenticationConverter
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono

@Component
class WsJwtServerAuthenticationConverter : ServerAuthenticationConverter {

    override fun convert(exchange: ServerWebExchange?): Mono<Authentication> {

        val protocols = exchange?.request?.headers?.get("Sec-WebSocket-Protocol") ?: return Mono.empty()

        val parts = protocols
            .flatMap { it.split(",") }
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (parts.size > 1) {
            val index = parts.indexOf("jwt")
            if (index != -1 && index + 1 < parts.size) {
                println("Before the returning an Authentication token")
                val token = parts[index + 1]
                return Mono.just(UsernamePasswordAuthenticationToken(token, token))
            }
        }

        return Mono.empty()
    }

}