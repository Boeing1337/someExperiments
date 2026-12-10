package fintech.cabinet.config

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.amqp.core.Binding
import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.DirectExchange
import org.springframework.amqp.core.Queue
import org.springframework.amqp.core.QueueBuilder
import org.springframework.amqp.rabbit.connection.ConnectionFactory
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter
import org.springframework.amqp.support.converter.MessageConverter
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Конфигурация RabbitMQ: очереди уведомлений с DLX (dead-letter exchange) и retry.
 */
@Configuration
class RabbitConfig {
    private val log = KotlinLogging.logger {}

    companion object {
        const val EXCHANGE = "notifications.exchange"
        const val QUEUE = "notifications"
        const val DLQ = "notifications.dlq"
        const val ROUTING_KEY = "notification.send"
        const val DL_ROUTING_KEY = "dead"
    }

    @Bean
    fun notificationsExchange(): DirectExchange = DirectExchange(EXCHANGE, true, false)

    @Bean("notificationsQueue")
    fun notificationsQueue(): Queue =
        QueueBuilder.durable(QUEUE)
            .withArgument("x-dead-letter-exchange", EXCHANGE)
            .withArgument("x-dead-letter-routing-key", DL_ROUTING_KEY)
            .build()

    @Bean
    fun notificationsDlq(): Queue = QueueBuilder.durable(DLQ).build()

    @Bean
    fun notificationsBinding(
        @Qualifier("notificationsQueue") queue: Queue,
        exchange: DirectExchange,
    ): Binding = BindingBuilder.bind(queue).to(exchange).with(ROUTING_KEY)

    @Bean
    fun notificationsDlqBinding(exchange: DirectExchange): Binding =
        BindingBuilder.bind(notificationsDlq()).to(exchange).with(DL_ROUTING_KEY)

    @Bean
    fun messageConverter(): MessageConverter = Jackson2JsonMessageConverter()

    @Bean
    fun rabbitTemplate(
        connectionFactory: ConnectionFactory,
        messageConverter: MessageConverter,
    ): RabbitTemplate {
        val template = RabbitTemplate(connectionFactory)
        template.messageConverter = messageConverter
        return template
    }
}
