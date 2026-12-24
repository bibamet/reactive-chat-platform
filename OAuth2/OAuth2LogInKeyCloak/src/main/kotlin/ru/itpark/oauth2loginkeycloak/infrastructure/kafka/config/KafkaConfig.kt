package ru.itpark.oauth2loginkeycloak.infrastructure.kafka.config

import org.apache.kafka.common.TopicPartition
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory
import org.springframework.kafka.core.ConsumerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.ContainerProperties
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries

@Configuration
class KafkaConfig(
    private val kafkaTemplate: KafkaTemplate<String, Any>,
    @Value("\${spring.kafka.listener.auto-startup:true}")
    private val listenerAutoStartup: Boolean,
) {

    @Bean
    fun kafkaListenerContainerFactory(consumerFactory: ConsumerFactory<String, Any>): ConcurrentKafkaListenerContainerFactory<String, Any> {
        val factory = ConcurrentKafkaListenerContainerFactory<String, Any>()
        factory.consumerFactory = consumerFactory
        factory.setAutoStartup(listenerAutoStartup)
        factory.containerProperties.ackMode = ContainerProperties.AckMode.MANUAL
        factory.setCommonErrorHandler(commonErrorHandler())
        return factory
    }

    @Bean
    fun commonErrorHandler(): DefaultErrorHandler {

        val recoverer = DeadLetterPublishingRecoverer(kafkaTemplate) { record, ex ->
            val topicname = if (record.topic().endsWith(".DLT")) record.topic() else record.topic() + ".DLT"
            TopicPartition(topicname, record.partition())
        }

        val backoff = ExponentialBackOffWithMaxRetries(5).apply {
            initialInterval = 1_000L
            multiplier = 2.0
            maxInterval = 10_000L
        }

        return DefaultErrorHandler(recoverer, backoff).apply {
            isAckAfterHandle = true
            addNotRetryableExceptions(IllegalStateException::class.java)
        }

    }


}