package com.ainterview.service;

import com.ainterview.model.EvaluationStatus;
import com.ainterview.repository.AnswerSubmissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class EvaluationRecoveryScheduler {

    private final AnswerSubmissionRepository submissionRepository;
    private final SubmissionResultService resultService;

    @Scheduled(fixedDelay = 15000)
    public void recoverExpiredClaims() {

        Instant now = Instant.now();

        var expired = submissionRepository
                .findByEvaluationStatusAndEvaluationLeaseExpiresAtBefore(
                        EvaluationStatus.RUNNING,
                        now
                );

        for (var submission : expired) {
            try {
                boolean recovered = resultService.recoverExpired(
                        submission.getId(), now
                );

                if (recovered) {
                    log.info("Recovered submission {}", submission.getId());
                }

            } catch (OptimisticLockingFailureException ex) {
                log.info("Submission {} was updated concurrently",
                        submission.getId());
            }
        }
    }
}