package com.ainterview.service;

import com.ainterview.dto.EvaluationResult;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("test")
public class FakeAnswerEvaluator implements AnswerEvaluator {
    @Override
    public EvaluationResult evaluate(EvaluationRequest request) {
        return new EvaluationResult(
                85,
                "Deterministic test evaluation",
                "O(n)",
                "O(n)",
                "Uses an appropriate approach",
                "Add more edge case handling"
        );
    }
}
