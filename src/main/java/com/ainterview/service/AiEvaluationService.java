package com.ainterview.service;

import com.ainterview.config.GeminiProperties;
import com.ainterview.dto.EvaluationResult;
import com.ainterview.exception.EvaluationException;
import com.ainterview.model.EvaluationFailureType;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.genai.errors.ApiException;
import com.google.genai.types.HttpOptions;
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
    private final GeminiProperties properties;

    public AiEvaluationService(
            @Value("${gemini.api.key}") String apiKey,
            ObjectMapper objectMapper,
            GeminiProperties properties
    ) {
        if(properties.timeoutMs() <= 0) {
            throw new IllegalArgumentException("Gemini timeout must be positive");
        }
        this.objectMapper = objectMapper;
        this.client = Client.builder()
                .apiKey(apiKey)
                .httpOptions(
                        HttpOptions.builder()
                                .timeout(properties.timeoutMs())
                                .build()
                )
                .build();
        this.properties = properties;
    }

    @Override
    public EvaluationResult evaluate(EvaluationRequest request){
        // Implementation for evaluating the answer submission
        String prompt = buildPrompt(request);
        String responseText = null;
        try{
            String modelName = properties.model();
            GenerateContentResponse response = client.models.generateContent(
                    modelName,
                    prompt,
                    null
            );
            responseText = response.text();
        } catch (ApiException ex) {
            throw new EvaluationException("Gemini Api request failed", classifyApiError(ex), ex);
        } catch (Exception e) {
            EvaluationFailureType failureType =
                    isTemporaryNetworkFailure(e)
                            ? EvaluationFailureType.TRANSIENT
                            : EvaluationFailureType.UNKNOWN;
            log.error("Error during AI evaluation", e);
            throw new EvaluationException("AI evaluation failed", failureType, e);
        }

        try {
            return parseResponse(Objects.requireNonNull(responseText));
        } catch (Exception e) {
            throw new EvaluationException("Invalid Gemini response", EvaluationFailureType.INVALID_RESPONSE, e);
        }
    }

    private String buildPrompt(EvaluationRequest request) {
        return switch (properties.promptVersion()) {
            case "v1" -> buildPromptV1(request);
            default -> throw new IllegalStateException(
                    "Unsupported prompt version: " + properties.promptVersion()
            );
        };
    }

    private String buildPromptV1(EvaluationRequest request) {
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

    private EvaluationResult parseResponse(String rawText) throws Exception {
        // strip Markdown code fences if Claude wraps it in ```json ... ```
        String cleaned = rawText
                .replaceAll("```json\\s*", "")
                .replaceAll("```\\s*", "")
                .trim();

        JsonNode json = objectMapper.readTree(cleaned);
        if(json == null || !json.isObject()) {
            throw new IllegalArgumentException("Invalid evaluation json");
        }

        JsonNode score = json.get("score");
        if(score == null || !score.isIntegralNumber() ||
            !score.canConvertToInt() || score.intValue() < 0 ||
                score.intValue() > 100

        ) {
            throw new IllegalArgumentException("Invalid evaluation score");
        }
        EvaluationResult result = objectMapper.readValue(cleaned, EvaluationResult.class);
        if (result.feedback() == null || result.feedback().isBlank()
                || result.timeComplexity() == null || result.timeComplexity().isBlank()
                || result.spaceComplexity() == null || result.spaceComplexity().isBlank()
                || result.strengths() == null || result.strengths().isBlank()
                || result.improvements() == null || result.improvements().isBlank()) {
            throw new IllegalArgumentException("Missing evaluation fields");
        }
        return result;
    }

    private EvaluationFailureType classifyApiError(ApiException exception) {
        int status = exception.code();

        if(status == 429 || status == 500
                || status == 502 || status == 503 || status == 504
        ) {
            return EvaluationFailureType.TRANSIENT;
        }
        if(status >= 400 && status < 500) {
            return EvaluationFailureType.PERMANENT;
        }
        return EvaluationFailureType.UNKNOWN;
    }

    private boolean isTemporaryNetworkFailure(Throwable error) {
        Throwable cause = error;

        while (cause != null) {
            if(cause instanceof java.net.SocketTimeoutException
                || cause instanceof java.net.ConnectException
                    || (cause instanceof java.io.InterruptedIOException
                    && "timeout".equalsIgnoreCase(cause.getMessage()))
            ) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

}

