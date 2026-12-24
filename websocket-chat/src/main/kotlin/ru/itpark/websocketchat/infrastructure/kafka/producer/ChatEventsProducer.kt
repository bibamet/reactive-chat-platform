package ru.itpark.websocketchat.infrastructure.kafka.producer

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import ru.itpark.chateventscontracts.contracts.ChatMessageSentEvent

@Service
class ChatEventsProducer(
    private val kafkaTemplate: KafkaTemplate<String, ChatMessageSentEvent>,
    @Value("\${app.kafka.topics.chat-messages}") private val topic: String,
) {

    private val log = LoggerFactory.getLogger(javaClass)

    fun publishMessageSentEvent(event: ChatMessageSentEvent): Mono<Void> {

        val key = event.chatId.toString()

        val future = kafkaTemplate.send(topic, key, event).toCompletableFuture()
        return Mono.fromFuture {
            println("Before the sending sent message event")
            future
        }.doOnNext { result ->
            val metadata = result.recordMetadata
            log.info(
                "Kafka published {}, chatId = {}, partition = {}, offset = {}",
                event.eventType, event.chatId, metadata.partition(), metadata.offset()
            )
            println("After the sending sent message event")
        }.then()

    }

}