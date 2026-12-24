package ru.itpark.websocketchat.infrastructure.websocket.sink

import kotlinx.coroutines.reactor.mono
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.stereotype.Component
import org.springframework.web.reactive.socket.CloseStatus
import org.springframework.web.reactive.socket.WebSocketHandler
import org.springframework.web.reactive.socket.WebSocketSession
import reactor.core.publisher.Mono
import ru.itpark.websocketchat.application.user.service.UserService
import ru.itpark.websocketchat.infrastructure.security.JwtUtils

@Component("wsInterceptor")
class AuthenticationInterceptor(
    private val jwtUtils: JwtUtils,
    private val userService: UserService,
    @Qualifier("chatHandler") private val delegate: WebSocketHandler,
) : WebSocketHandler {

    override fun getSubProtocols(): MutableList<String> {
        return mutableListOf("jwt")
    }

    override fun handle(session: WebSocketSession): Mono<Void> {

        val token = extractToken(session) ?: return session.close(CloseStatus.POLICY_VIOLATION.withReason("Invalid JWT"))

        if (!jwtUtils.isValidToken(token)) return session.close(CloseStatus.POLICY_VIOLATION.withReason("Invalid JWT"))

        val subject = jwtUtils.getClaims(token).subject

        return mono {
            userService.findByUsername(subject)
        }.onErrorResume(UsernameNotFoundException::class.java) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Invalid JWT")).then(Mono.empty())
        }.flatMap { user ->
            session.attributes["user"] = user
            println("Successfully found the user: ${user.username}")
            delegate.handle(session)
        }
    }


    private fun extractToken(session: WebSocketSession): String? {

        val protocols = session.handshakeInfo.headers["Sec-WebSocket-Protocol"].orEmpty()
        val parts = protocols.flatMap { it.split(",") }.map { it.trim() }.filter { it.isNotBlank() }

        if (parts.size > 1) {
            val indexJwt = parts.indexOf("jwt")
            if (indexJwt != -1 && indexJwt + 1 < parts.size) {
                return parts[indexJwt + 1]
            }
        }
        return null

    }

}