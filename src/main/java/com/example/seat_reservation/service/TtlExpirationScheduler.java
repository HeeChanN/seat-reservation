package com.example.seat_reservation.service;

import com.example.seat_reservation.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Scheduled job to release expired seat holds
 * Runs periodically to scan for HELD seats where expiresAt < NOW()
 * and returns them to AVAILABLE status
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TtlExpirationScheduler {

    private final SeatRepository seatRepository;
    private final IdempotencyService idempotencyService;

    /**
     * Release expired holds
     * Runs every 10 seconds (configurable via cron)
     *
     * Uses @Scheduled with fixedDelay to ensure previous execution completes
     * before starting next one
     */
    @Scheduled(fixedDelayString = "${scheduler.ttl-expiration.fixed-delay:10000}",
               initialDelayString = "${scheduler.ttl-expiration.initial-delay:5000}")
    @Transactional
    public void releaseExpiredHolds() {
        try {
            LocalDateTime now = LocalDateTime.now();
            int released = seatRepository.releaseExpiredHolds(now);

            if (released > 0) {
                log.info("Released {} expired holds at {}", released, now);
            } else {
                log.debug("No expired holds found at {}", now);
            }
        } catch (Exception e) {
            log.error("Error releasing expired holds", e);
            // Don't rethrow - let scheduler continue
        }
    }

    /**
     * Cleanup expired idempotency records
     * Runs every hour to remove old idempotency keys
     */
    @Scheduled(cron = "${scheduler.idempotency-cleanup.cron:0 0 * * * *}")
    @Transactional
    public void cleanupExpiredIdempotencyRecords() {
        try {
            int deleted = idempotencyService.cleanupExpired();
            if (deleted > 0) {
                log.info("Cleaned up {} expired idempotency records", deleted);
            }
        } catch (Exception e) {
            log.error("Error cleaning up idempotency records", e);
            // Don't rethrow - let scheduler continue
        }
    }
}
