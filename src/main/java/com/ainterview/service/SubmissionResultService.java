package com.ainterview.service;

import com.ainterview.dto.EvaluationResult;
import com.ainterview.exception.ResourceNotFoundException;
import com.ainterview.model.AnswerSubmission;
import com.ainterview.model.EvaluationFailureType;
import com.ainterview.model.EvaluationOutboxEvent;
import com.ainterview.model.EvaluationStatus;
import com.ainterview.repository.AnswerSubmissionRepository;
import com.ainterview.repository.EvaluationOutboxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SubmissionResultService {
    private final AnswerSubmissionRepository submissionRepository;
    private final EvaluationRetryPolicy retryPolicy;
    private final EvaluationOutboxRepository outboxRepository;

    @Transactional
    public Optional<UUID> start(Long id) {
        AnswerSubmission submission = submissionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Submission", id));

        if(submission.getEvaluationStatus() != EvaluationStatus.PENDING) {
            return Optional.empty();
        }
        UUID token = UUID.randomUUID();
        Instant expiresAt = Instant.now().plusSeconds(120);
        submission.startEvaluation(token, expiresAt);
        return Optional.of(token);
    }

    @Transactional
    public AnswerSubmission complete(Long id, UUID token, EvaluationResult result) {
        AnswerSubmission submission = submissionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Submission", id));

        submission.verifyClaim(token);
        submission.completeEvaluation(result);
        return submission;
    }

    @Transactional
    public AnswerSubmission fail(Long id, UUID token, String reason) {
        AnswerSubmission submission = submissionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Submission", id));

        submission.verifyClaim(token);
        submission.failEvaluation(reason);

        return submission;
    }

    @Transactional
    public boolean recoverExpired(Long id, Instant now) {
        AnswerSubmission submission = submissionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Submission", id));

        if(!submission.isLeaseExpired(now)) {
            return false;
        }

        if(retryPolicy.shouldRetry(
                EvaluationFailureType.TRANSIENT,
                submission.getEvaluationAttempts())
        ) {
            submission.requeueExpiredEvaluation(now);
            Instant availableAt = now.plus(retryPolicy.retryDelay(submission.getEvaluationAttempts()));

            outboxRepository.save(
                    new EvaluationOutboxEvent(
                            submission.getId(),
                            availableAt
                    )
            );
            return true;
        }

        submission.failEvaluation("Evaluation attempts exhausted");
        return false;
    }

    @Transactional
    public void handleFailure (
            Long id,
            UUID token,
            EvaluationFailureType failureType
    ) {
        AnswerSubmission submission = submissionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Submission", id));
        submission.verifyClaim(token);

        int attempts = submission.getEvaluationAttempts();

        if(retryPolicy.shouldRetry(failureType, attempts)) {
            Instant availableAt = Instant.now().plus(retryPolicy.retryDelay(attempts));
            submission.requeueEvaluation(token);
            outboxRepository.save(
                    new EvaluationOutboxEvent(id, availableAt)
            );
        } else {
            submission.failEvaluation("Evaluation failed: " + failureType);
        }
    }
}
