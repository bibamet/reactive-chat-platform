package ru.itpark.websocketchat.application.message.service

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onEmpty
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import ru.itpark.grpc.chat.GetChatMessagesResponse
import ru.itpark.websocketchat.application.message.mapper.MessageMapper
import ru.itpark.websocketchat.infrastructure.repo.ChatParticipantRepo
import ru.itpark.websocketchat.infrastructure.repo.MessageRepo
import ru.itpark.websocketchat.presentation.message.dto.commands.ChatMessageCommand
import ru.itpark.websocketchat.presentation.message.dto.responses.ChatMessageResponse

@Service
class MessageService(
    private val messageRepo: MessageRepo,
    private val chatParticipantRepo: ChatParticipantRepo,
    private val messageMapper: MessageMapper,

    ) {

    private val logger = LoggerFactory.getLogger(MessageService::class.java)

    suspend fun saveMessage(message: ChatMessageCommand): ChatMessageResponse {

        val newMessage = messageMapper.toMessage(message)
        val savedMessage = messageRepo.save(newMessage)
        return messageMapper.toResponse(savedMessage)

    }

    fun findAllMessagesByChatId(chatId: Long, limit_val: Int): Flow<GetChatMessagesResponse> {
        val foundMessages = messageRepo.getLastRowsByChatId(chatId, limit_val)
        return foundMessages.map {
            logger.info("MessageService.Mapping message ${it.id} in the MessageService")
            messageMapper.toGetChatMessagesResponse(it)
        }.onEmpty {
            logger.warn("MessageService.No messages found for chatId")
        }.catch { e ->
            logger.error("MessageService.findAllMessagesByChatId failed. chatId={}, limit={}", chatId, limit_val, e)
            throw e
        }
    }

}