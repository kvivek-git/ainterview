package com.ainterview.repository;

import com.ainterview.model.EvaluationOutboxEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EvaluationOutboxRepository extends JpaRepository<EvaluationOutboxEvent, UUID> {
    List<EvaluationOutboxEvent> findByPublishedAtIsNullAndAvailableAtLessThanEqual(Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EvaluationOutboxEvent> findFirstByPublishedAtIsNullAndAvailableAtLessThanEqualOrderByCreatedAtAsc(Instant now);
}
