package com.ainterview.exception;

import com.ainterview.model.EvaluationFailureType;

public class EvaluationException extends RuntimeException {
    private final EvaluationFailureType failureType;
    public EvaluationException(String message, EvaluationFailureType failureType, Throwable cause) {
        super(message, cause);
        this.failureType = failureType;
    }

    public EvaluationFailureType getFailureType() {
        return failureType;
    }
}
