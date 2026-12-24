package ru.itpark.websocketchat.infrastructure.websocket.configs

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.reactive.HandlerMapping
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping
import org.springframework.web.reactive.socket.WebSocketHandler
import org.springframework.web.reactive.socket.server.WebSocketService
import org.springframework.web.reactive.socket.server.support.HandshakeWebSocketService
import org.springframework.web.reactive.socket.server.support.WebSocketHandlerAdapter
import org.springframework.web.reactive.socket.server.upgrade.ReactorNettyRequestUpgradeStrategy
import reactor.netty.http.server.WebsocketServerSpec

@Configuration
class WebSocketConfig(
    @Qualifier("chatHandler")
    private val chatWebSocketHandler: WebSocketHandler,
) {

    @Bean
    fun handlerAdapter(webSocketService: WebSocketService): WebSocketHandlerAdapter = WebSocketHandlerAdapter(webSocketService)

    @Bean
    fun handlerMapping(): HandlerMapping {
            val mapping = mapOf<String, WebSocketHandler>(
            "/ws/chat" to chatWebSocketHandler
        )
        val order = -1
        return SimpleUrlHandlerMapping(mapping, order)
    }

    @Bean
    fun webSocketService(): WebSocketService {

        val requestUpgradeStrategy = ReactorNettyRequestUpgradeStrategy {
            WebsocketServerSpec.builder()
                .maxFramePayloadLength(64 * 1024)
        }

        return HandshakeWebSocketService(requestUpgradeStrategy)
    }

}