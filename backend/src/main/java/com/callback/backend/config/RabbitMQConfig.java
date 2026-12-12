package com.callback.backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
public class RabbitMQConfig {

    public static final String DIRECT_EXCHANGE = "callback.direct.exchange";
    public static final String DLX_EXCHANGE = "callback.dlx.exchange";

    public static final String QUEUE_CRITICAL = "callback.queue.critical";
    public static final String QUEUE_HIGH = "callback.queue.high";
    public static final String QUEUE_STANDARD = "callback.queue.standard";
    public static final String QUEUE_DLQ = "callback.queue.dlq";

    public static final String ROUTING_CRITICAL = "priority.critical";
    public static final String ROUTING_HIGH = "priority.high";
    public static final String ROUTING_STANDARD = "priority.standard";
    public static final String ROUTING_DLQ = "dlq";

    @Bean
    public DirectExchange directExchange() {
        return new DirectExchange(DIRECT_EXCHANGE);
    }

    @Bean
    public DirectExchange dlxExchange() {
        return new DirectExchange(DLX_EXCHANGE);
    }

    @Bean
    public Queue criticalQueue() {
        return QueueBuilder.durable(QUEUE_CRITICAL)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", ROUTING_DLQ)
                .build();
    }

    @Bean
    public Queue highQueue() {
        return QueueBuilder.durable(QUEUE_HIGH)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", ROUTING_DLQ)
                .build();
    }

    @Bean
    public Queue standardQueue() {
        return QueueBuilder.durable(QUEUE_STANDARD)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", ROUTING_DLQ)
                .build();
    }

    @Bean
    public Queue dlqQueue() {
        return QueueBuilder.durable(QUEUE_DLQ).build();
    }

    @Bean
    public Binding criticalBinding(Queue criticalQueue, DirectExchange directExchange) {
        return BindingBuilder.bind(criticalQueue).to(directExchange).with(ROUTING_CRITICAL);
    }

    @Bean
    public Binding highBinding(Queue highQueue, DirectExchange directExchange) {
        return BindingBuilder.bind(highQueue).to(directExchange).with(ROUTING_HIGH);
    }

    @Bean
    public Binding standardBinding(Queue standardQueue, DirectExchange directExchange) {
        return BindingBuilder.bind(standardQueue).to(directExchange).with(ROUTING_STANDARD);
    }

    @Bean
    public Binding dlqBinding(Queue dlqQueue, DirectExchange dlxExchange) {
        return BindingBuilder.bind(dlqQueue).to(dlxExchange).with(ROUTING_DLQ);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter();
        converter.setAlwaysConvertToInferredType(true);
        return converter;
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        // mandatory: wiadomość, której broker nie może dostarczyć do żadnej kolejki, wraca do nadawcy
        // zamiast zniknąć; publisher sprawdza to w CorrelationData.getReturned() (P1-3).
        template.setMandatory(true);
        template.setReturnsCallback(returned -> log.error(
                "Broker zwrócił wiadomość bez kolejki docelowej: exchange={}, routingKey={}, kod={} {}",
                returned.getExchange(), returned.getRoutingKey(), returned.getReplyCode(), returned.getReplyText()));
        return template;
    }
}