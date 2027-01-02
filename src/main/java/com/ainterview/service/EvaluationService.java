package com.ainterview.service;

import com.ainterview.dto.EvaluationResult;
import com.ainterview.exception.EvaluationException;
import com.ainterview.exception.ResourceNotFoundException;
import com.ainterview.model.AnswerSubmission;
import com.ainterview.model.Question;
import com.ainterview.repository.AnswerSubmissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluationService {
    private final AnswerEvaluator evaluator;
    private final SubmissionResultService submissionResultService;
    private final SubmissionClaimService claimService;
    private final AnswerSubmissionRepository submissionRepository;

    public void evaluate(Long submissionId) {

        var claim = claimService.tryClaim(submissionId);
        if(claim.isEmpty()) {
            log.info("Skipping already claimed or processed submission {}", submissionId);
            return;
        }

        UUID token = claim.get();

        AnswerSubmission submission = submissionRepository.findWithQuestionById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission", submissionId));
        Question question = submission.getQuestion();

        EvaluationRequest request = new EvaluationRequest(
                question.getTitle(),
                question.getDescription(),
                question.getExpectedApproach(),
                submission.getLanguage(),
                submission.getCode()
        );

        try {
            EvaluationResult result = evaluator.evaluate(request);
            submission = submissionResultService.complete(submission.getId(), token, result);
        } catch (EvaluationException ex) {
            log.warn("Evaluation failed for submission {} with type {}", submission.getId(), ex.getFailureType());
            submissionResultService.handleFailure(submissionId, token, ex.getFailureType());
        }
    }
}
