//package ru.itpark.websocketchat.infrastructure.websocket.sink
//
//import kotlinx.coroutines.runBlocking
//import org.assertj.core.api.Assertions.assertThat
//import org.junit.jupiter.api.Test
//import org.junit.jupiter.api.TestInstance
//import org.springframework.beans.factory.annotation.Autowired
//import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient
//import org.springframework.boot.test.context.SpringBootTest
//import org.springframework.boot.test.web.server.LocalServerPort
//import org.springframework.context.annotation.Import
//import org.springframework.test.web.reactive.server.WebTestClient
//import org.springframework.web.reactive.socket.CloseStatus
//import org.springframework.web.reactive.socket.client.ReactorNettyWebSocketClient
//import reactor.core.publisher.Mono
//import ru.itpark.websocketchat.DBConfiguration
//import ru.itpark.websocketchat.application.user.service.UserService
//import ru.itpark.websocketchat.domain.chat.Chat
//import ru.itpark.websocketchat.domain.chat_participant.ChatParticipant
//import ru.itpark.websocketchat.infrastructure.repo.ChatParticipantRepo
//import ru.itpark.websocketchat.infrastructure.repo.ChatRepo
//import ru.itpark.websocketchat.infrastructure.security.JwtUtils
//import java.net.URI
//import java.sql.Timestamp
//import java.time.Duration
//import java.util.*
//import java.util.concurrent.atomic.AtomicReference
//
//@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
//@AutoConfigureWebTestClient
//@TestInstance(TestInstance.Lifecycle.PER_CLASS)
//@Import(DBConfiguration::class)
//class ChatHandlerTest(
//    @LocalServerPort val port: Int,
//    @Autowired val jwtUtils: JwtUtils,
//    @Autowired val userService: UserService,
//) {
//
//    @Autowired
//    lateinit var testClient: WebTestClient
//    private val wsClient = ReactorNettyWebSocketClient()
//
//    @Autowired
//    lateinit var chatParticipantRepo: ChatParticipantRepo
//
//    @Autowired
//    lateinit var chatRepo: ChatRepo
//
//    @Test
//    fun `WS should deliver message to subscriber`() {
//
//        runBlocking {
//
//            val chat = Chat(
//                id = null,
//                "Test",
//                1L,
//                Timestamp(System.currentTimeMillis()),
//            )
//
//            chatRepo.save(chat)
//
//            val chatParticipant = ChatParticipant(
//                1L,
//                1L,
//                Timestamp(System.currentTimeMillis()),
//                "admin"
//            )
//
//            chatParticipantRepo.save(chatParticipant)
//
//            val foundUser = userService.findByUsername("admin")
//            val accessToken = jwtUtils.generateAccessToken(foundUser)
//            val chatId = 1L
//            val uri = URI("ws://localhost:${port}/ws/chat?chatId=$chatId&token=$accessToken")
//
//            val received = Collections.synchronizedList(mutableListOf<String>())
//            val closeRef = AtomicReference<CloseStatus>()
//
//            wsClient.execute(uri) { session ->
//
//                session.closeStatus()
//                    .doOnNext { cs ->
//                        println(">>> CLOSED: code=${cs.code}, reason=${cs.reason}")
//                        closeRef.set(cs)
//                    }
//                    .subscribe()
//
//                val incoming = session
//                    .receive()
//                    .take(2L)
//                    .map { it.payloadAsText }
//                    .doOnNext(received::add)
//
//                val send = session.send(
//                    Mono.just(session.textMessage("""{"type":"message","chatId":$chatId,"text":"hello"}"""))
//                )
//
//                Mono.`when`(send, incoming.then())
//
//            }.block(Duration.ofSeconds(2))
//
//            closeRef?.get()?.let { println("Ошибка: $it") }
//
//            assertThat(received).hasSize(2)
//            assertThat(received[1]).contains("hello")
//        }
//
//    }
//
//}