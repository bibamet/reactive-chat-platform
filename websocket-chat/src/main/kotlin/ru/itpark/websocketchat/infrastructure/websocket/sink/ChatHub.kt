package ru.itpark.websocketchat.infrastructure.websocket.sink

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Component
import org.springframework.web.reactive.socket.WebSocketMessage
import org.springframework.web.reactive.socket.WebSocketSession
import reactor.core.publisher.Flux
import reactor.core.publisher.Sinks
import ru.itpark.websocketchat.presentation.message.dto.WsOut
import java.util.concurrent.ConcurrentHashMap

@Component
class ChatHub(
    private val jacksonMapper: ObjectMapper,
) {

    private val chats = ConcurrentHashMap<Long, Sinks.Many<WsOut>>()

    fun getChat(chatId: Long): Sinks.Many<WsOut> =
        chats.computeIfAbsent(chatId) {
            Sinks.many().replay().limit(50)
        }

    fun emit(chatId: Long, msg: WsOut) =
        getChat(chatId).tryEmitNext(msg)

    fun outbound(chatId: Long, session: WebSocketSession): Flux<WebSocketMessage> {
        return getChat(chatId).asFlux()
            .map { msg ->
                jacksonMapper.writeValueAsString(msg)
            }.map { json ->
                session.textMessage(json)
            }

    }

    fun tryCleanup(chatId: Long) {
        chats[chatId]?.let { if (it.currentSubscriberCount() == 0) chats.remove(chatId) }
    }

}