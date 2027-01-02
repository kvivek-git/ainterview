package com.ainterview.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {
    private static final String EXCHANGE = "evaluation.exchange";
    private static final String QUEUE = "evaluation.queue";
    private static final String ROUTING_KEY = "evaluation.requested";

    @Bean
    public DirectExchange evaluationExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue evaluationQueue() {
        return new Queue(QUEUE, true);
    }

    @Bean
    public Binding evaluationBinding(
            @Qualifier("evaluationQueue") Queue queue,
            @Qualifier("evaluationExchange") DirectExchange exchange
    ) {
        return BindingBuilder.bind(queue)
                .to(exchange)
                .with(ROUTING_KEY);
    }

    @Bean
    public ApplicationRunner declareRabbitMQ(AmqpAdmin admin) {
        return args -> admin.initialize();
    }

}
