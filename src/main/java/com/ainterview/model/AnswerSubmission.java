package com.ainterview.model;

import com.ainterview.dto.EvaluationResult;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Entity
@Table(name = "answer_submissions")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AnswerSubmission {
    @Id
    @GeneratedValue
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private InterviewSession interviewSession;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProgrammingLanguage language;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String code;

    @Column(nullable = false)
    private Date submittedAt;

    private Integer score;

    @Column(columnDefinition = "TEXT")
    private String aiFeedback;

    private String timeComplexity;

    private String spaceComplexity;

    @Column(columnDefinition = "TEXT")
    private String strengths;

    @Column(columnDefinition = "TEXT")
    private String improvements;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private EvaluationStatus evaluationStatus = EvaluationStatus.PENDING;

    @Column(columnDefinition = "TEXT")
    private String evaluationFailureReason;

    @Column(nullable = false)
    @Builder.Default
    private int evaluationAttempts = 0;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column
    private Instant evaluationLeaseExpiresAt;

    @Column
    private UUID evaluationClaimToken;

    @PrePersist
    public void prePersist(){
        if(submittedAt == null)
            submittedAt = new Date();

        if(evaluationStatus == null) {
            evaluationStatus = EvaluationStatus.PENDING;
        }
    }

    public void startEvaluation(UUID token, Instant expiresAt) {
        if(evaluationStatus != EvaluationStatus.PENDING) {
            throw new IllegalStateException("Only pending submissions can start evaluations");
        }

        this.evaluationStatus = EvaluationStatus.RUNNING;
        this.evaluationAttempts++;
        this.evaluationClaimToken = token;
        this.evaluationLeaseExpiresAt = expiresAt;
    }

    public void completeEvaluation(EvaluationResult result) {
        if (evaluationStatus != EvaluationStatus.RUNNING) {
            throw new IllegalStateException(
                    "Evaluation is not running"
            );
        }
        if(result == null || result.score() < 0 || result.score() > 100) {
            throw  new IllegalArgumentException("Invalid evaluation result");
        }

        this.score = result.score();
        this.aiFeedback = result.feedback();
        this.timeComplexity = result.timeComplexity();
        this.spaceComplexity = result.spaceComplexity();
        this.strengths = result.strengths();
        this.improvements = result.improvements();
        this.evaluationFailureReason = null;
        this.evaluationStatus = EvaluationStatus.COMPLETED;
        this.evaluationClaimToken = null;
        this.evaluationLeaseExpiresAt = null;
    }

    public void failEvaluation(String reason) {
        if (evaluationStatus != EvaluationStatus.RUNNING) {
            throw new IllegalStateException(
                    "Evaluation is not running"
            );
        }
        this.score = null;
        this.aiFeedback = null;
        this.timeComplexity = null;
        this.spaceComplexity = null;
        this.strengths = null;
        this.improvements = null;
        this.evaluationFailureReason = reason;
        this.evaluationStatus = EvaluationStatus.FAILED;
        this.evaluationClaimToken = null;
        this.evaluationLeaseExpiresAt = null;
    }

    public void verifyClaim(UUID token) {
        if(evaluationStatus != EvaluationStatus.RUNNING
            || token == null
                || !token.equals(evaluationClaimToken)
        ) {
            throw new IllegalStateException("Evaluation claim is no longer valid");
        }
    }

    public boolean isLeaseExpired(Instant now) {
        return evaluationStatus == EvaluationStatus.RUNNING
                && evaluationLeaseExpiresAt != null
                && !evaluationLeaseExpiresAt.isAfter(now);
    }

    public void requeueExpiredEvaluation(Instant now) {
        if (!isLeaseExpired(now)) {
            throw new IllegalStateException(
                    "Evaluation lease has not expired"
            );
        }

        this.evaluationStatus = EvaluationStatus.PENDING;
        this.evaluationClaimToken = null;
        this.evaluationLeaseExpiresAt = null;
    }

    public void requeueEvaluation(UUID token) {
        verifyClaim(token);

        this.evaluationStatus = EvaluationStatus.PENDING;
        this.evaluationClaimToken = null;
        this.evaluationLeaseExpiresAt = null;
    }
}
