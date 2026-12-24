//package ru.itpark.websocketchat.infrastructure.websocket.flux
//
//import org.springframework.stereotype.Component
//import org.springframework.web.reactive.socket.WebSocketSession
//import reactor.core.publisher.Flux
//import reactor.core.publisher.Mono
//import java.util.concurrent.ConcurrentHashMap
//
//@Component
//class WebSocketSessionManager {
//
//    private val sessionsByUserId = ConcurrentHashMap<Long, MutableSet<WebSocketSession>>()
//    private val sessionsByChatId = ConcurrentHashMap<Long, MutableSet<WebSocketSession>>()
//    private val chatsBySession = ConcurrentHashMap<String, MutableSet<Long>>()
//
//    fun registerSession(userId: Long, session: WebSocketSession) {
//        sessionsByUserId.compute(userId) { _, set ->
//            (set ?: ConcurrentHashMap.newKeySet()).apply { add(session) }
//        }
//    }
//
//    fun joinChat(chatId: Long, session: WebSocketSession) {
//        sessionsByChatId.compute(chatId) { _, set ->
//            (set ?: ConcurrentHashMap.newKeySet()).apply { add(session) }
//        }
//        chatsBySession.compute(session.id) { _, set ->
//            (set ?: ConcurrentHashMap.newKeySet()).apply { add(chatId) }
//        }
//    }
//
//    fun leaveChat(chatId: Long, session: WebSocketSession) {
//        sessionsByChatId[chatId]?.apply {
//            remove(session)
//            if (isEmpty()) sessionsByChatId.remove(chatId)
//        }
//
//        chatsBySession[session.id]?.apply {
//            remove(chatId)
//            if (isEmpty()) chatsBySession.remove(session.id)
//        }
//
//    }
//
//    fun removeSession(userId: Long, session: WebSocketSession) {
//
//        val usersSessions = sessionsByUserId[userId] ?: return
//        usersSessions.remove(session)
//        if (usersSessions.isEmpty()) sessionsByUserId.remove(userId)
//
//        chatsBySession.remove(session.id)?.forEach { chatId ->
//            sessionsByChatId[chatId]?.remove(session)
//            if (sessionsByChatId[chatId]?.isEmpty() == true) sessionsByChatId.remove(chatId)
//        }
//
//    }
//
//    fun broadcast(chatId: Long, msg: String): Mono<Void> {
//
//        val sessions = sessionsByChatId[chatId] ?: return Mono.empty()
//        return Flux.fromIterable(sessions)
//            .flatMap { session ->
//                session.send(Mono.just(session.textMessage(msg)))
//                    .onErrorResume { _ ->
//                        leaveChat(chatId, session)
//                        Mono.empty()
//                    }
//            }.then()
//
//    }
//
//    fun isSessionInChat(chatId: Long, session: WebSocketSession): Boolean {
//
//        return sessionsByChatId[chatId]?.let {
//            it.contains(session)
//        } ?: false
//
//    }
//
//}
