package com.ainterview.service;

import com.ainterview.dto.EvaluationResult;
import com.ainterview.exception.EvaluationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import com.google.genai.Client;
import com.google.genai.types.GenerateContentResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Objects;

@Service
@Profile("!test")
@Slf4j
public class AiEvaluationService implements AnswerEvaluator {
    private final Client client;
    private final ObjectMapper objectMapper;

    public AiEvaluationService(
            @Value("${gemini.api.key}") String apiKey,
            ObjectMapper objectMapper
    ) {
        this.objectMapper = objectMapper;
        this.client = Client.builder().apiKey(apiKey).build();
    }

    @Override
    public EvaluationResult evaluate(EvaluationRequest request){
        // Implementation for evaluating the answer submission
        String prompt = buildPrompt(request);
        try{
            String modelName = "gemini-3.5-flash";
            GenerateContentResponse response = client.models.generateContent(
                    modelName,
                    prompt,
                    null
            );
            return parseResponse(Objects.requireNonNull(response.text()));
        } catch (Exception e) {
            log.error("Error during AI evaluation: {}", e.getMessage());
            throw new EvaluationException("AI evaluation failed", e);
        }
    }

    private String buildPrompt(EvaluationRequest request) {
        return """
            You are an expert technical interviewer evaluating a coding submission.
            
            ## Question
            Title: %s
            Description: %s
            
            ## Expected Approach
            %s
            
            ## Candidate's Submission
            Language: %s
            
            ```%s
            %s
            ```
            
            ## Your Task
            Evaluate this submission and respond ONLY with a JSON object in this exact format,
            no explanation before or after:
            
            {
              "score": <integer 0-100>,
              "feedback": "<2-3 sentence overall assessment>",
              "timeComplexity": "<Big-O time complexity of their solution>",
              "spaceComplexity": "<Big-O space complexity of their solution>",
              "strengths": "<what the candidate did well>",
              "improvements": "<specific things to improve>"
            }
            
            Scoring guide:
            - 90-100: Optimal solution, clean code, correct complexity
            - 70-89:  Correct solution with minor inefficiencies or style issues
            - 50-69:  Partially correct or suboptimal approach
            - 30-49:  Shows understanding but significant issues
            - 0-29:   Incorrect or missing solution
            """.formatted(
                request.questionTitle(),
                request.questionDescription(),
                request.expectedApproach(),
                request.language().name().toLowerCase(),
                request.language().name().toLowerCase(),
                request.code()
        );
    }

//    private EvaluationResult fallbackResult() {
//        return new EvaluationResult(
//                0,
//                "Evaluation unavailable at this time. Please try again later.",
//                "N/A", "N/A", "N/A", "N/A"
//        );
//    }

    private EvaluationResult parseResponse(String rawText) throws Exception {
        // strip Markdown code fences if Claude wraps it in ```json ... ```
        String cleaned = rawText
                .replaceAll("```json\\s*", "")
                .replaceAll("```\\s*", "")
                .trim();

        return objectMapper.readValue(cleaned, EvaluationResult.class);
    }

}

