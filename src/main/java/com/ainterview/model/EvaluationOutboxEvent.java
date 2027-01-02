package com.ainterview.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "evaluation_outbox")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EvaluationOutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private Long submissionId;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant availableAt;

    private Instant publishedAt;

    public EvaluationOutboxEvent(Long submissionId, Instant availableAt) {
        this.submissionId = submissionId;
        this.availableAt = availableAt;
        this.createdAt = Instant.now();
    }

    public void markPublished(Instant now) {
        this.publishedAt = now;
    }
}
