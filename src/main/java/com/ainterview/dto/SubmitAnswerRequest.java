package com.ainterview.dto;

import com.ainterview.model.ProgrammingLanguage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SubmitAnswerRequest {
    @NotNull(message = "Session Id is required")
    @Positive(message = "Session Id must be positive")
    private Long sessionId;

    @NotNull(message = "Question Id is required")
    @Positive(message = "Question Id must be positive")
    private Long questionId;

    @NotNull(message = "Language is required")
    private ProgrammingLanguage language;

    @NotBlank
    @Size(max = 50000)
    private String code;
}
