package com.ainterview.service;

import com.ainterview.model.ProgrammingLanguage;

public record EvaluationRequest(
        String questionTitle,
        String questionDescription,
        String expectedApproach,
        ProgrammingLanguage language,
        String code
) {
}
