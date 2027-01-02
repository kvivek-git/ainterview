package com.ainterview.service;

import com.ainterview.model.AnswerSubmission;
import com.ainterview.model.EvaluationFailureType;
import com.ainterview.model.EvaluationOutboxEvent;
import com.ainterview.model.EvaluationStatus;
import com.ainterview.repository.AnswerSubmissionRepository;
import com.ainterview.repository.EvaluationOutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SubmissionResultServiceTest {
    @Mock
    private AnswerSubmissionRepository submissions;
    @Mock
    private EvaluationOutboxRepository outbox;

    private SubmissionResultService service;
    private final UUID token = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new SubmissionResultService(
                submissions, new EvaluationRetryPolicy(), outbox);
    }

    private AnswerSubmission running(int attempts, Instant expiry) {
        AnswerSubmission submission = AnswerSubmission.builder()
                .id(1L)
                .evaluationStatus(EvaluationStatus.RUNNING)
                .evaluationAttempts(attempts)
                .evaluationClaimToken(token)
                .evaluationLeaseExpiresAt(expiry)
                .build();
        when(submissions.findById(1L)).thenReturn(Optional.of(submission));
        return submission;
    }

    @Test
    void transientFailureSchedulesRetry() {
        Instant before = Instant.now();
        AnswerSubmission submission = running(1, before.plusSeconds(120));

        service.handleFailure(1L, token, EvaluationFailureType.TRANSIENT);

        assertEquals(EvaluationStatus.PENDING, submission.getEvaluationStatus());
        assertEquals(1, submission.getEvaluationAttempts());
        assertNull(submission.getEvaluationClaimToken());
        ArgumentCaptor<EvaluationOutboxEvent> event =
                ArgumentCaptor.forClass(EvaluationOutboxEvent.class);
        verify(outbox).save(event.capture());
        assertEquals(1L, event.getValue().getSubmissionId());
        assertFalse(event.getValue().getAvailableAt().isBefore(before.plusSeconds(5)));
    }

    @Test
    void exhaustedRetriesFailWithoutNewEvent() {
        AnswerSubmission submission = running(3, Instant.now().plusSeconds(120));

        service.handleFailure(1L, token, EvaluationFailureType.TRANSIENT);

        assertEquals(EvaluationStatus.FAILED, submission.getEvaluationStatus());
        verifyNoInteractions(outbox);
    }

    @Test
    void permanentFailureDoesNotRetry() {
        AnswerSubmission submission = running(1, Instant.now().plusSeconds(120));

        service.handleFailure(1L, token, EvaluationFailureType.PERMANENT);

        assertEquals(EvaluationStatus.FAILED, submission.getEvaluationStatus());
        verifyNoInteractions(outbox);
    }

    @Test
    void expiredClaimSchedulesRecovery() {
        Instant now = Instant.now();
        AnswerSubmission submission = running(1, now.minusSeconds(1));

        assertTrue(service.recoverExpired(1L, now));

        assertEquals(EvaluationStatus.PENDING, submission.getEvaluationStatus());
        assertNull(submission.getEvaluationClaimToken());
        verify(outbox).save(any(EvaluationOutboxEvent.class));
    }

    @Test
    void liveClaimIsNotRecovered() {
        Instant now = Instant.now();
        AnswerSubmission submission = running(1, now.plusSeconds(120));

        assertFalse(service.recoverExpired(1L, now));

        assertEquals(EvaluationStatus.RUNNING, submission.getEvaluationStatus());
        verifyNoInteractions(outbox);
    }

    @Test
    void expiredFinalAttemptFails() {
        Instant now = Instant.now();
        AnswerSubmission submission = running(3, now.minusSeconds(1));

        assertFalse(service.recoverExpired(1L, now));

        assertEquals(EvaluationStatus.FAILED, submission.getEvaluationStatus());
        verifyNoInteractions(outbox);
    }

    @Test
    void staleTokenCannotScheduleRetry() {
        AnswerSubmission submission = running(1, Instant.now().plusSeconds(120));

        assertThrows(IllegalStateException.class, () ->
                service.handleFailure(1L, UUID.randomUUID(), EvaluationFailureType.TRANSIENT));

        assertEquals(EvaluationStatus.RUNNING, submission.getEvaluationStatus());
        verifyNoInteractions(outbox);
    }
}
