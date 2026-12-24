package ru.itpark.websocketchat.infrastructure.grpc

import io.grpc.Status
import io.grpc.StatusRuntimeException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import net.devh.boot.grpc.server.service.GrpcService
import org.slf4j.LoggerFactory
import org.springframework.security.core.userdetails.UsernameNotFoundException
import ru.itpark.grpc.chat.*
import ru.itpark.websocketchat.application.chat.ChatService
import ru.itpark.websocketchat.application.chat_participant.ChatParticipantService
import ru.itpark.websocketchat.application.message.service.MessageService
import ru.itpark.websocketchat.application.user.service.UserService
import ru.itpark.websocketchat.domain.chat.dto.responses.toProtoTimestamp
import ru.itpark.websocketchat.infrastructure.grpc.context.GrpcAuthContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds

@GrpcService
class ChatGrpcService(
    private val chatService: ChatService,
    private val authContext: GrpcAuthContext,
    private val messageService: MessageService,
    private val chatParticipantService: ChatParticipantService,
    private val userService: UserService,
) : ChatServiceGrpcKt.ChatServiceCoroutineImplBase() {

    private val logger = LoggerFactory.getLogger(ChatGrpcService::class.java)

    override suspend fun getChatById(request: GetChatByIdRequest): GetChatByIdResponse {
        logger.info("We are in the getChatById() method.")

        getPrincipal()
        getRoles()

        if (request.id <= 0) throw Status.INVALID_ARGUMENT.withDescription("Id can't be negative or equal zero.")
            .asRuntimeException()

        val foundChat = chatService.getChatById(request.id)
            ?: throw Status.NOT_FOUND.withDescription("Chat with id = ${request.id} was not found").asRuntimeException()

        try {
            return GetChatByIdResponse.newBuilder()
                .setId(foundChat.id)
                .setTitle(foundChat.title)
                .setCreatedBy(foundChat.createdBy)
                .setCreatedAt(foundChat.createdAt.toProtoTimestamp())
                .build()
        } catch (e: Exception) {
            throw Status.INTERNAL.withDescription("Unknown Error").asRuntimeException()
        }

    }

    override fun getChatMessages(request: GetChatMessagesRequest): Flow<GetChatMessagesResponse> = flow {

        val principal = getPrincipal()
        val roles = getRoles()

        val user = try {
            userService.findByUsername(principal)
        } catch (exception: UsernameNotFoundException) {
            throw Status.NOT_FOUND.withDescription("User not found. ${exception.message}").asRuntimeException()
        }

        if (request.chatId <= 0) throw Status.INVALID_ARGUMENT.withDescription("Id can't be negative or equal zero.")
            .asRuntimeException()

        if (!chatParticipantService.isUserInChat(user.id, request.chatId))
            throw Status.PERMISSION_DENIED.withDescription("User with id = ${user.id} isn't participant of chat with id = ${request.chatId}")
                .asRuntimeException()

        val limit = request.limit.coerceIn(1, 100)

        messageService.findAllMessagesByChatId(request.chatId, limit)
            .collect {
                logger.info("ChatGrpc.Pushing message with id ${it.messageId}")
                delay(100.milliseconds)
                emit(it)
            }

    }.onCompletion { action ->
        when (action) {
            null -> logger.info("ChatGrpc.GetChatMessages completed successfully for chat-id=${request.chatId}.")
            is CancellationException -> logger.info(
                "ChatGrpc.GetChatMessages cancelled by the client, chat-id=${request.chatId}.",
                action
            )

            else -> logger.error("ChatGrpc.Completed with error:\n ${action}")
        }
    }.catch { e ->
        when (e) {
            is StatusRuntimeException -> {
                logger.error("ChatGrpc.getChatMessages failed. Info: ${e.message}", e)
                throw e
            }

            is CancellationException -> {
                logger.error("ChatGrpc.getChatMessages cancelled by the client. Info: ${e.message}", e)
                throw e
            }

            else -> {
                logger.error("ChatGrpc.getChatMessages unknown error. Error: ${e.message}", e)
                throw Status.INTERNAL
                    .withDescription(e.message ?: "Internal server error while getting chat messages")
                    .withCause(e)
                    .asRuntimeException()
            }
        }
    }

    private fun getPrincipal(): String = (authContext.SUBJECT_CONTEXT_KEY.get()
        ?: throw Status.UNAUTHENTICATED
            .withDescription("No auth principal")
            .asRuntimeException())

    private fun getRoles(): String = (authContext.AUTHORITIES_CONTEXT_KEY.get()
        ?: throw Status.UNAUTHENTICATED
            .withDescription("No user's auth roles")
            .asRuntimeException())
}