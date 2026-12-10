package fintech.cabinet.modules.notifications

import com.fasterxml.jackson.databind.ObjectMapper
import fintech.cabinet.config.RabbitConfig
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.amqp.core.Message
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.amqp.support.AmqpHeaders
import org.springframework.messaging.handler.annotation.Header
import org.springframework.messaging.handler.annotation.Payload
import org.springframework.stereotype.Component
import java.util.UUID

private val log = KotlinLogging.logger {}

/**
 * Consumer notifications queue.
 * In production: replace stub senders with real SMS/push/email providers.
 */
@Component
class NotificationsConsumer(
    private val objectMapper: ObjectMapper,
) {

    @RabbitListener(queues = [RabbitConfig.QUEUE])
    fun onMessage(
        @Payload payload: ByteArray,
        @Header(name = AmqpHeaders.DELIVERY_TAG) deliveryTag: Long,
        channel: com.rabbitmq.client.Channel,
    ) {
        try {
            val notification = objectMapper.readTree(payload)
            val userId = UUID.fromString(notification.path("userId").asText())
            val channelName = notification.path("channel").asText()
            val title = notification.path("title").asText("")
            val body = notification.path("body").asText()
            // Persist to DB (in production) and send via provider
            log.info { "Stub send $channelName to user=$userId: $title — $body" }
            // Acknowledge
            channel.basicAck(deliveryTag, false)
        } catch (e: Exception) {
            log.error(e) { "Failed to process notification" }
            // Reject, do not requeue (DLQ will receive)
            channel.basicNack(deliveryTag, false, false)
        }
    }
}
