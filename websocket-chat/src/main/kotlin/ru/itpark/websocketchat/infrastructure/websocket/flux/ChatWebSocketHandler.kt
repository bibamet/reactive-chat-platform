//package ru.itpark.websocketchat.infrastructure.websocket.flux
//
//import com.fasterxml.jackson.databind.ObjectMapper
//import kotlinx.coroutines.reactor.mono
//import org.springframework.http.HttpHeaders
//import org.springframework.security.core.userdetails.UsernameNotFoundException
//import org.springframework.stereotype.Component
//import org.springframework.web.reactive.socket.CloseStatus
//import org.springframework.web.reactive.socket.WebSocketHandler
//import org.springframework.web.reactive.socket.WebSocketSession
//import org.springframework.web.util.UriComponentsBuilder
//import reactor.core.publisher.Mono
//import reactor.core.scheduler.Schedulers
//import ru.itpark.websocketchat.application.chat_participant.ChatParticipantService
//import ru.itpark.websocketchat.application.message.mapper.MessageMapper
//import ru.itpark.websocketchat.application.message.service.MessageService
//import ru.itpark.websocketchat.application.user.service.UserService
//import ru.itpark.websocketchat.infrastructure.security.JwtUtils
//import ru.itpark.websocketchat.presentation.message.dto.WsIn
//import ru.itpark.websocketchat.presentation.message.dto.WsOut
//import ru.itpark.websocketchat.presentation.message.dto.responses.ChatMessageResponse
//import ru.itpark.websocketchat.presentation.user.dto.responses.UserResponse
//import java.net.URI
//
//@Component
//class ChatWebSocketHandler(
//    private val jwtUtils: JwtUtils,
//    private val sessionManager: WebSocketSessionManager,
//    private val userService: UserService,
//    private val messageService: MessageService,
//    private val jacksonObjectMapper: ObjectMapper,
//    private val messageMapper: MessageMapper,
//    private val chatParticipantService: ChatParticipantService,
//) : WebSocketHandler {
//
//    override fun handle(session: WebSocketSession): Mono<Void> {
//
//        val token = extractToken(session.handshakeInfo.headers, session.handshakeInfo.uri)
//        if (token == null || !jwtUtils.isValidToken(token)) {
//            return session.close(CloseStatus.POLICY_VIOLATION)
//        }
//
//        val username = jwtUtils.getClaims(token).subject
//
//        return mono {
//            userService.findByUsername(username)
//        }.onErrorResume(UsernameNotFoundException::class.java) {
//            session.close(CloseStatus.POLICY_VIOLATION)
//            Mono.empty()
//        }.flatMap { foundUser ->
//
//            sessionManager.registerSession(foundUser.id, session)
//
//            session.receive()
//                .map { it.payloadAsText }
//                .flatMap { json ->
//                    Mono.fromCallable { jacksonObjectMapper.readValue(json, WsIn::class.java) }
//                        .subscribeOn(Schedulers.boundedElastic())
//                }.onErrorResume { e ->
//                    val err = WsOut.Error(message = e.message ?: "Bad payload")
//                    val error = jacksonObjectMapper.writeValueAsString(err)
//
//                    session.send(Mono.just(session.textMessage(error))).then(Mono.empty())
//                }.concatMap { event ->
//                    when (event) {
//                        is WsIn.Join -> handleJoinEvent(foundUser, event, session)
//                        is WsIn.Leave -> handleLeaveEvent(foundUser, event, session)
//                        is WsIn.ChatCommandMessage -> handleMessage(foundUser, event, session)
//                    }
//                }.doFinally { signal ->
//                    println("Session closed for signal: $signal")
//                    sessionManager.removeSession(foundUser.id, session)
//                }.then()
//        }
//
//    }
//
//    private fun handleLeaveEvent(foundUser: UserResponse, event: WsIn.Leave, session: WebSocketSession): Mono<Void> {
//
//        sessionManager.leaveChat(event.chatId, session)
//        val response = WsOut.UserLeft(foundUser.id, event.chatId, foundUser.username)
//        return sessionManager.broadcast(event.chatId, jacksonObjectMapper.writeValueAsString(response))
//
//    }
//
//    private fun handleMessage(
//        foundUser: UserResponse,
//        event: WsIn.ChatCommandMessage,
//        session: WebSocketSession
//    ): Mono<Void> {
//
//        var dto = messageMapper.toDto(event)
//        dto = dto.copy(senderId = foundUser.id)
//
//        if (!sessionManager.isSessionInChat(event.chatId, session)) return session.close(CloseStatus.POLICY_VIOLATION)
//
//        return mono {
//            chatParticipantService.isUserInChat(foundUser.id, event.chatId)
//        }.flatMap { isUserInChat ->
//
//            if (!isUserInChat) return@flatMap Mono.empty<ChatMessageResponse>()
//            mono {
//                messageService.saveMessage(dto)
//            }
//
//        }.flatMap { response ->
//            val responseWs = messageMapper.toResponseWs(response)
//            sessionManager.broadcast(event.chatId, jacksonObjectMapper.writeValueAsString(responseWs))
//        }
//
//    }
//
//    private fun handleJoinEvent(foundUser: UserResponse, event: WsIn.Join, session: WebSocketSession): Mono<Void> {
//
//        return mono {
//            chatParticipantService.isUserInChat(foundUser.id, event.chatId)
//        }.flatMap { isUserInChat ->
//
//            if (!isUserInChat) return@flatMap session.close(CloseStatus.POLICY_VIOLATION)
//
//            sessionManager.joinChat(event.chatId, session)
//
//            val response =
//                WsOut.UserJoined(chatId = event.chatId, userId = foundUser.id, username = foundUser.username)
//
//            sessionManager.broadcast(event.chatId, jacksonObjectMapper.writeValueAsString(response))
//        }
//
//    }
//
//    private fun extractToken(headers: HttpHeaders, uri: URI): String? {
//
//        headers["sec-websocket-protocol"]
//            ?.firstOrNull()
//            ?.takeIf { it.isNotBlank() }
//            ?.let { return it }
//
//        headers
//            .getFirst(HttpHeaders.AUTHORIZATION)
//            ?.takeIf { it.startsWith("Bearer ") }
//            ?.let { return it.substringAfter("Bearer ") }
//
//        return UriComponentsBuilder
//            .fromUri(uri)
//            .build()
//            .queryParams
//            .getFirst("token")
//
//    }
//
//}
