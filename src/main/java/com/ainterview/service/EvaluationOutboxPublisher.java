package com.ainterview.service;

import com.ainterview.model.EvaluationOutboxEvent;
import com.ainterview.repository.EvaluationOutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class EvaluationOutboxPublisher {
    private final EvaluationOutboxRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publishNext() {
        var event = outboxRepository
                .findFirstByPublishedAtIsNullAndAvailableAtLessThanEqualOrderByCreatedAtAsc(
                        Instant.now()
                );

        if(event.isEmpty()) {
            return;
        }

        EvaluationOutboxEvent outbox = event.get();
        CorrelationData correlation = new CorrelationData(
                UUID.randomUUID().toString()
        );

        try {
            rabbitTemplate.convertAndSend(
                    "evaluation.exchange",
                    "evaluation.requested",
                    outbox.getSubmissionId().toString(),
                    correlation
            );

            var confirm = correlation.getFuture()
                    .get(5, TimeUnit.SECONDS);

            if (confirm.ack() && correlation.getReturned() == null) {
                outbox.markPublished(Instant.now());
                log.info("Published outbox event {}", outbox.getId());
            } else {
                log.info("RabbitMQ did not route or confirm event {}", outbox.getId());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Failed to publish event {}", outbox.getId(), e);
        }
    }
}
