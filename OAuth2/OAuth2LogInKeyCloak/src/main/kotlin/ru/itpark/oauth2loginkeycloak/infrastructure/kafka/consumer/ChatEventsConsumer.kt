package ru.itpark.oauth2loginkeycloak.infrastructure.kafka.consumer

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.support.Acknowledgment
import org.springframework.stereotype.Component
import ru.itpark.chateventscontracts.contracts.ChatMessageSentEvent
import ru.itpark.oauth2loginkeycloak.application.message.service.MessageService
import ru.itpark.oauth2loginkeycloak.domain.message.MessageSentEvent

@Component
class ChatEventsConsumer(
    @Value("\${app.kafka.topics.chat-messages}")
    private val topic: String,
    private val messageService: MessageService,
) {

    private val logger = LoggerFactory.getLogger(javaClass)

    @KafkaListener(topics = ["\${app.kafka.topics.chat-messages}"],
        groupId = "\${app.kafka.group-id}",
        containerFactory = "kafkaListenerContainerFactory")
    fun onMessage(event: ChatMessageSentEvent, ack: Acknowledgment) {

        if (event.text.contains("FAIL")) throw RuntimeException("OOPS, it's done!")

//        try {
        logger.info(
            "BFF consumed eventVersion={}, eventType={}, message_id={}, chatId={}, senderId={}, text={}, createdAt={}",
            event.eventVersion,
            event.eventType,
            event.message_id,
            event.chatId,
            event.senderId,
            event.text,
            event.createdAt
        )

        val newMsg = MessageSentEvent(
            text = event.text,
            senderId = event.senderId,
            chatId = event.chatId,
            message_id = event.message_id,
            createdAt = event.createdAt,
            eventVersion = event.eventVersion,
            eventType = event.eventType
        )

        messageService.upsertByMessageId(newMsg)
            .then()
            .doOnSuccess { ack.acknowledge() }
            .doOnError { e ->
                logger.error("Failed to process event message_id={}", event.message_id, e)
            }.doOnError {
                throw it
            }
            .subscribe()

        // TODO: тут позже добавим реальную обработку:
        // - инвалидация кэша
        // - уведомления / записи / аналитика
        // - дедупликация по message_id


//        } catch (e: Exception) {
//        logger.error("Failed to process event message_id={}", event.message_id, e)
        // ack НЕ делаем -> сообщение будет перечитано
//            throw e
//        }
    }

}