package ru.itpark.oauth2loginkeycloak.infrastructure.kafka.consumer

import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.support.Acknowledgment
import org.springframework.stereotype.Component
import ru.itpark.chateventscontracts.contracts.ChatMessageSentEvent

@Component
class DeadLetterTopicConsumer {

    private val logger = LoggerFactory.getLogger(DeadLetterTopicConsumer::class.java)

    @KafkaListener(
        topics = ["\${app.kafka.topics.chat-messages}.DLT"],
        containerFactory = "kafkaListenerContainerFactory",
        groupId = "\${app.kafka.group-id}-dlt"
    )
    fun onDeadLetterEvent(event: ChatMessageSentEvent, ack: Acknowledgment) {
        logger.error("DLT received a new event: message_id = {}, chat_id = {}", event.message_id, event.chatId)
        ack.acknowledge()
    }

}