package com.ainterview.service;


import com.ainterview.dto.EvaluationResult;

public interface AnswerEvaluator {
    EvaluationResult evaluate(EvaluationRequest request);
}
