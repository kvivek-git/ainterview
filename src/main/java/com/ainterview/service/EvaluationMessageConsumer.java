package com.ainterview.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EvaluationMessageConsumer {
    private final EvaluationService evaluationService;

    @RabbitListener(queues = "evaluation.queue")
    public void consume(String message) {
        Long submissionId;
        try {
            submissionId = Long.valueOf(message);
        } catch (NumberFormatException e) {
            throw new AmqpRejectAndDontRequeueException("Invalid submission id", e);
        }

        log.info("Received evaluation for message {}", submissionId);

        evaluationService.evaluate(submissionId);
    }
}
