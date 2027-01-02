package com.ainterview.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SubmissionClaimService {
    private final SubmissionResultService resultService;

    public Optional<UUID> tryClaim(Long id) {
        try {
            return resultService.start(id);
        } catch (OptimisticLockingFailureException e) {
            return Optional.empty();
        }
    }
}
