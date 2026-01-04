package com.example.seat_reservation.service;

import com.example.seat_reservation.domain.entity.Idempotency;
import com.example.seat_reservation.repository.IdempotencyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final IdempotencyRepository idempotencyRepository;

    private static final int DEFAULT_TTL_HOURS = 24;

    /**
     * Check if request with this idempotency key was already processed
     * @param scope Operation scope (e.g., "HOLD", "CONFIRM")
     * @param idemKey Idempotency key from client
     * @return Optional containing cached response if exists
     */
    @Transactional(readOnly = true)
    public Optional<Idempotency> findExisting(String scope, String idemKey) {
        return idempotencyRepository.findByScopeAndIdemKey(scope, idemKey);
    }

    /**
     * Save idempotency record for this request
     * Uses REQUIRES_NEW to ensure it's saved even if outer transaction rolls back
     *
     * @param scope Operation scope
     * @param idemKey Idempotency key
     * @param responseStatus HTTP status code
     * @param responseBody Response body as JSON
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void save(String scope, String idemKey, int responseStatus, String responseBody) {
        try {
            Idempotency record = Idempotency.builder()
                    .scope(scope)
                    .idemKey(idemKey)
                    .responseStatus(responseStatus)
                    .responseBody(responseBody)
                    .expiresAt(LocalDateTime.now().plusHours(DEFAULT_TTL_HOURS))
                    .build();

            idempotencyRepository.save(record);
            log.debug("Saved idempotency record: scope={}, key={}", scope, idemKey);
        } catch (Exception e) {
            // If save fails (e.g., duplicate key), log but don't fail the request
            log.warn("Failed to save idempotency record: scope={}, key={}, error={}",
                     scope, idemKey, e.getMessage());
        }
    }

    /**
     * Cleanup expired idempotency records
     * Should be called by scheduled job
     */
    @Transactional
    public int cleanupExpired() {
        int deleted = idempotencyRepository.deleteExpired(LocalDateTime.now());
        if (deleted > 0) {
            log.info("Cleaned up {} expired idempotency records", deleted);
        }
        return deleted;
    }
}
