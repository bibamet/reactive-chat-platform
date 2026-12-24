package ru.itpark.websocketchat.infrastructure.websocket.sink

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import kotlinx.coroutines.reactor.mono
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.core.io.buffer.DataBufferUtils
import org.springframework.http.HttpHeaders
import org.springframework.security.core.Authentication
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.CrossOrigin
import org.springframework.web.reactive.socket.CloseStatus
import org.springframework.web.reactive.socket.WebSocketHandler
import org.springframework.web.reactive.socket.WebSocketSession
import org.springframework.web.util.UriComponentsBuilder
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers
import ru.itpark.chateventscontracts.contracts.ChatMessageSentEvent
import ru.itpark.websocketchat.application.chat_participant.ChatParticipantService
import ru.itpark.websocketchat.application.message.mapper.MessageMapper
import ru.itpark.websocketchat.application.message.service.MessageService
import ru.itpark.websocketchat.infrastructure.kafka.producer.ChatEventsProducer
import ru.itpark.websocketchat.infrastructure.redis.config.RateLimitKeyFactory
import ru.itpark.websocketchat.infrastructure.redis.ratelimit.RedisRateLimiter
import ru.itpark.websocketchat.infrastructure.websocket.sink.exceptions.RateLimitExceededException
import ru.itpark.websocketchat.infrastructure.websocket.sink.exceptions.TooBigFrameException
import ru.itpark.websocketchat.presentation.message.dto.WsIn
import ru.itpark.websocketchat.presentation.message.dto.WsOut
import ru.itpark.websocketchat.presentation.user.dto.responses.UserResponse
import java.net.URI
import java.time.Duration

@Component
@CrossOrigin(value = ["*"])
class ChatHandler(

    private val kafkaProducer: ChatEventsProducer,
    private val chatHub: ChatHub,
    private val chatParticipantService: ChatParticipantService,
    private val jacksonMapper: ObjectMapper,
    private val messageService: MessageService,
    private val messageMapper: MessageMapper,
    @Qualifier("luaRedisRateLimiter")
    private val redisRateLimiter: RedisRateLimiter,

    ) : WebSocketHandler {

    private val logger = LoggerFactory.getLogger(ChatHandler::class.java)

    companion object {
        private const val MAX_FRAME_BYTES = 64 * 1024
        private const val MAX_PER_SEC = 2
    }

    override fun getSubProtocols(): MutableList<String> {
        return mutableListOf("jwt")
    }

    override fun handle(session: WebSocketSession): Mono<Void> {

        println("Type of principal is ${session.handshakeInfo.principal::class.java}")

//        val token = extractToken(session) ?: return session.close(CloseStatus.POLICY_VIOLATION) //1
//        if (!jwtUtils.isValidToken(token)) return session.close(CloseStatus.POLICY_VIOLATION)   //1
//
//        val username = jwtUtils.getClaims(token).subject                                        //1

//        if (!(session.attributes.containsKey("user") && session.attributes["user"] is UserResponse)) {    //2
//            return session.close(CloseStatus.TLS_HANDSHAKE_FAILURE)                                       //2
//        }                                                                                                 //2
//
//        val user: UserResponse = session.attributes["user"] as UserResponse                               //2

        val chatId = getUriParam(session.handshakeInfo.uri, "chatId")?.toLong()
            ?: return session.close(CloseStatus.POLICY_VIOLATION)

//        return Mono.defer { Mono.just(user) }                                                             //2
//          return mono { userService.findByUsername(username) }                    //1
//            .onErrorResume(UsernameNotFoundException::class.java) {               //1
//                session.close(CloseStatus.POLICY_VIOLATION).then(Mono.empty())    //1
//            }                                                                     //1
        return session.handshakeInfo.principal
            .cast(Authentication::class.java)
            .switchIfEmpty(session.close(CloseStatus.POLICY_VIOLATION.withReason("No auth")).then(Mono.empty()))


            .flatMap { userAuth ->

                val user = userAuth.principal as? UserResponse
                    ?: return@flatMap session.close(CloseStatus.POLICY_VIOLATION.withReason("Bad principal type"))

                mono {
                    chatParticipantService.isUserInChat(user.id, chatId)
                }
                    .flatMap { isAllowed ->

                        if (!isAllowed) return@flatMap session.close(CloseStatus.POLICY_VIOLATION)
                        val outbound = chatHub.outbound(chatId, session)

                        val inbound = session.receive()
                            .handle { msg, sink ->
                                val size = msg.payload.readableByteCount()
                                if (size > MAX_FRAME_BYTES) sink.error(TooBigFrameException(size))
                                else {
                                    DataBufferUtils.retain(msg.payload) // не рекомендуется, т.к. можно забыть сделать DataBufferUtils.release(msg.payload)
                                    sink.next(msg) // поэтому рекомендуется передавать дальше sink.next(msg.payloadAsText)
                                }
                            }
                            .flatMap { msg ->
                                redisRateLimiter.tryAcquire(
                                    RateLimitKeyFactory.getChatMessagesKey(user.id),
                                    MAX_PER_SEC.toLong(),
                                    Duration.ofSeconds(2L)
                                ).map { result ->
                                    if (!result.allowed) throw RateLimitExceededException()
                                    msg.payloadAsText
                                }.doFinally {
                                    DataBufferUtils.release(msg.payload)
                                }
                            }
//                            .window(Duration.ofSeconds(1))
//                            .flatMap { win ->
//                                win.index().handle<WebSocketMessage> { msg, sink ->
//                                    if (msg.t1 < MAX_PER_SEC) sink.next(msg.t2)
//                                    else sink.error(RateLimitExceededException())
//                                }
//                            }
                            .flatMap { json ->
                                Mono.fromCallable { jacksonMapper.readValue<WsIn>(json) }
                                    .subscribeOn(Schedulers.boundedElastic())
                            }.flatMap { input ->
                                when (input) {
                                    is WsIn.ChatCommandMessage -> handleMessage(chatId, input, user)
                                    is WsIn.Join -> Mono.empty()
                                    is WsIn.Leave -> Mono.empty()
                                }
                            }.onErrorResume(TooBigFrameException::class.java) {
                                session.close(CloseStatus.TOO_BIG_TO_PROCESS)
                            }.onErrorResume(RateLimitExceededException::class.java) {
                                session.send { Mono.just(session.textMessage("rate limit exceeded")) }
//                                session.close(CloseStatus.POLICY_VIOLATION.withReason("rate limit exceeded"))
                            }
                            .onErrorResume {
                                val error = WsOut.Error(it.message ?: "Bad payload")
                                session.send(Mono.just(session.textMessage(jacksonMapper.writeValueAsString(error))))
                                    .then(Mono.empty())
                            }.then()

                        val userJoined = WsOut.UserJoined(userId = user.id, chatId = chatId, username = user.username)
                        chatHub.emit(chatId, userJoined)

                        session.send(outbound)
                            .and(inbound)
                            .doFinally {
                                val userLeft =
                                    WsOut.UserLeft(userId = user.id, chatId = chatId, username = user.username)
                                chatHub.emit(chatId, userLeft)
                                chatHub.tryCleanup(chatId)
                            }
                    }

            }.onErrorResume { err ->
                Mono.empty()
            }.then()
    }

    private fun handleMessage(chatId: Long, msg: WsIn, user: UserResponse): Mono<Void> {

        val preparedMsg = msg as WsIn.ChatCommandMessage
        var dto = messageMapper.toDto(preparedMsg)
        dto = dto.copy(senderId = user.id)

        return mono {
            val result = messageService.saveMessage(dto)
            result
        }.map {
            it.senderName = user.username
            messageMapper.toResponseWs(it)
        }.doOnNext {
            chatHub.emit(chatId, it)
        }.delayUntil {
            val event = ChatMessageSentEvent(
                chatId = preparedMsg.chatId,
                text = preparedMsg.text,
                senderId = dto.senderId,
                message_id = it.message_id
            )
            publishSentMessageEvent(event)
                .onErrorResume {
                    Mono.empty()
                }
                .then()
        }.then()

    }

    private fun publishSentMessageEvent(event: ChatMessageSentEvent): Mono<Void> {
        return kafkaProducer.publishMessageSentEvent(event)
    }

    private fun extractToken(session: WebSocketSession): String? {

        val headers = session.handshakeInfo.headers
        headers["sec-websocket-protocol"]
            ?.firstOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        headers
            .getFirst(HttpHeaders.AUTHORIZATION)
            ?.takeIf { it.startsWith("Bearer ") }
            ?.let { return it.removePrefix("Bearer ") }

        return getUriParam(session.handshakeInfo.uri, "token")

    }

    private fun getUriParam(uri: URI, paramName: String): String? = UriComponentsBuilder
        .fromUri(uri)
        .build()
        .queryParams
        .getFirst(paramName)
}