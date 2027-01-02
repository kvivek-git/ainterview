package com.ainterview.service;

import com.ainterview.model.EvaluationFailureType;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class EvaluationRetryPolicy {
    private static final int MAX_ATTEMPTS = 3;

    public boolean shouldRetry(
            EvaluationFailureType failureType,
            int attemptsMade
    ) {
        return failureType == EvaluationFailureType.TRANSIENT
                && attemptsMade >= 1 && attemptsMade < MAX_ATTEMPTS;
    }

    public Duration retryDelay(int attemptsMade) {
        return switch(attemptsMade) {
            case 1 -> Duration.ofSeconds(5);
            case 2 -> Duration.ofSeconds(10);
            default -> throw new IllegalArgumentException("No retry delay for this attempt");
        };
    }
}
