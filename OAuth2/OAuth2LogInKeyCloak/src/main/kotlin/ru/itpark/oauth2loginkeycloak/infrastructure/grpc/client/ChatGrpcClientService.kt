package ru.itpark.oauth2loginkeycloak.infrastructure.grpc.client

import io.grpc.Metadata
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import net.devh.boot.grpc.client.inject.GrpcClient
import org.apache.logging.log4j.util.Strings
import org.slf4j.LoggerFactory
import org.springframework.security.access.AccessDeniedException
import org.springframework.stereotype.Service
import ru.itpark.grpc.chat.*
import ru.itpark.oauth2loginkeycloak.infrastructure.grpc.dto.ChatMessageDto
import ru.itpark.oauth2loginkeycloak.infrastructure.grpc.dto.ChatResponseDto
import ru.itpark.oauth2loginkeycloak.infrastructure.grpc.dto.toInstant
import ru.itpark.oauth2loginkeycloak.infrastructure.handlers.exceptions.contracts.*
import java.util.concurrent.TimeUnit
import kotlin.random.Random.Default.nextInt

@Service
class ChatGrpcClientService {

    companion object {
        private val AUTHORIZATION_KEY = Metadata.Key.of<String>("authorization", Metadata.ASCII_STRING_MARSHALLER)
    }

    @GrpcClient("chat-service")
    private lateinit var chatStub: ChatServiceGrpcKt.ChatServiceCoroutineStub
    private val logger = LoggerFactory.getLogger(ChatGrpcClientService::class.java)

    suspend fun getChatById(chatId: Long, accessToken: String): ChatResponseDto {

        val request = GetChatByIdRequest.newBuilder()
            .setId(chatId)
            .build()

        val stubWithDeadline = chatStub.withDeadlineAfter(800, TimeUnit.MILLISECONDS)
        val headers = getAuthMetadata(accessToken)

        return try {
            executeWithDeadline(stubWithDeadline, request, headers)
        } catch (e: StatusException) {
            handleGrpcStatus(e, e.status)
        }
    }

    fun getChatMessages(chatId: Long, accessToken: String): Flow<ChatMessageDto> {

        val limit = nextInt(1, 101)
        val authMetadata = getAuthMetadata(accessToken)

        val request = GetChatMessagesRequest.newBuilder()
            .setChatId(chatId)
            .setLimit(limit)
            .build()

        val stubWithDeadline = chatStub.withDeadlineAfter(10, TimeUnit.SECONDS)

        return stubWithDeadline
            .getChatMessages(request, authMetadata)
            .map {
                logger.info("Mapping message with id ${it.id}")
                getChatMessageDto(it)
            }.onCompletion { cause ->
                when (cause) {
                    null -> logger.info("GetChatMessages's call finished successfully. Chat-id: ${chatId}")
                    is StatusException -> logger.info("SE GetChatMessages's call finished with status: ${cause.status}. Error message: ${cause.message}")
                    is StatusRuntimeException -> logger.info("RSE GetChatMessages's call finished with status: ${cause.status}. Error message: ${cause.message}")
                    is CancellationException -> logger.info("GetChatMessages's call was cancelled. ChatId: ${chatId}")
                    else -> logger.error("GetChatMessages's call finished with error. Error: ${cause.message}")
                }
            }
            .catch { e ->
                logger.error("We are in the exception's catch block. Info: ${e.message}", e)
                when (e) {
                    is StatusException -> handleGrpcStatus(e, e.status)
                    is StatusRuntimeException -> handleGrpcStatus(e, e.status)
                    else -> throw e
                }
            }
    }

    private fun handleGrpcStatus(ex: Exception, status: Status): Nothing {
        when (status.code) {
            Status.Code.NOT_FOUND -> throw CustomUserNotFoundException(status.description ?: "User not found")
            Status.Code.PERMISSION_DENIED -> throw UserIsNotParticipant(
                status.description ?: "User is not participant of this chat"
            )

            Status.Code.INVALID_ARGUMENT -> throw IllegalArgumentException(status.description)
            Status.Code.DEADLINE_EXCEEDED -> throw DownstreamTimeoutException(
                status.description ?: "Downstream timed out"
            )

            Status.Code.UNAVAILABLE -> throw DownstreamUnavailableException(
                status.description ?: "Downstream unavailable"
            )

            Status.Code.UNAUTHENTICATED -> throw AccessDeniedException(
                status.description ?: "Missing or invalid authorization token"
            )

            else -> throw ex
        }
    }

    private fun getAuthMetadata(accessToken: String): Metadata = Metadata().apply {
        put(
            AUTHORIZATION_KEY,
            Strings.concat("Bearer ", accessToken)
        )
    }

    private suspend fun executeWithDeadline(
        stubWithDeadline: ChatServiceGrpcKt.ChatServiceCoroutineStub,
        request: GetChatByIdRequest,
        headers: Metadata,
    ): ChatResponseDto {
        try {
            val response = stubWithDeadline.getChatById(request, headers)
            return getChatResponseDto(response)
        } catch (e: StatusException) {
            when (e.status.code) {
                Status.Code.UNAVAILABLE -> {
                    delay(100)
                    val response = stubWithDeadline.getChatById(request, headers)
                    return getChatResponseDto(response)
                }

                else -> throw e
            }
        }
    }

    private fun getChatResponseDto(response: GetChatByIdResponse): ChatResponseDto = ChatResponseDto(
        id = response.id,
        title = response.title,
        createdBy = response.createdBy,
        createdAt = response.createdAt.toInstant(),
    )

    private fun getChatMessageDto(response: GetChatMessagesResponse): ChatMessageDto =
        ChatMessageDto(
            id = response.id,
            chatId = response.chatId,
            senderId = response.senderId,
            text = response.text,
            timestamp = response.timestamp.toInstant()!!,
            messageId = response.messageId
        )

}