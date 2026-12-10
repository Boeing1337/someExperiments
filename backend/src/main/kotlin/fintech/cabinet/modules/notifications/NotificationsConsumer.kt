package fintech.cabinet.modules.notifications

import fintech.cabinet.config.RabbitConfig
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.messaging.handler.annotation.Payload
import org.springframework.stereotype.Component

private val log = KotlinLogging.logger {}

/**
 * Формат сообщения в notifications.exchange (публикуют TransfersService/AuthService).
 */
data class NotificationMsg(
    val userId: String = "",
    val channel: String = "",
    val title: String? = null,
    val body: String? = null,
)

/**
 * Consumer notifications queue.
 * In production: replace stub senders with real SMS/push/email providers.
 * Ack делает контейнер (AUTO); при исключении сообщение уйдёт по конфигу retry/DLQ.
 */
@Component
class NotificationsConsumer {
    @RabbitListener(queues = [RabbitConfig.QUEUE])
    fun onMessage(
        @Payload notification: NotificationMsg,
    ) {
        log.info {
            "Stub send ${notification.channel} to user=${notification.userId}: " +
                "${notification.title.orEmpty()} — ${notification.body.orEmpty()}"
        }
    }
}
