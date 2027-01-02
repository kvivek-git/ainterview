package com.ainterview.dto;

import com.ainterview.model.Difficulty;
import com.ainterview.model.Question;

public record CandidateQuestionResponse (
        Long id,
        String title,
        String description,
        Difficulty difficulty,
        String topic,
        String company,
        String starterCode
) {
    public static CandidateQuestionResponse from(Question question) {
        return new CandidateQuestionResponse(
                question.getId(),
                question.getTitle(),
                question.getDescription(),
                question.getDifficulty(),
                question.getTopic(),
                question.getCompany(),
                question.getStarterCode()
        );
    }
}
