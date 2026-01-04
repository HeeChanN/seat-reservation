package com.example.seat_reservation.service.strategy;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.dto.HoldRequest;
import com.example.seat_reservation.dto.HoldResponse;
import com.example.seat_reservation.exception.SeatConflictException;
import com.example.seat_reservation.exception.SeatNotFoundException;
import com.example.seat_reservation.repository.SeatRepository;
import com.example.seat_reservation.retry.ExponentialBackoffRetryPolicy;
import com.example.seat_reservation.retry.RetryConfig;
import com.example.seat_reservation.retry.RetryExhaustedException;
import com.example.seat_reservation.retry.RetryPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * DB_OPTIMISTIC_LOCK Strategy - JPA @Version-based optimistic locking with retry
 *
 * Purpose: Handle high-concurrency scenarios with automatic retry on version conflicts
 *
 * Approach:
 * 1. Read seat (JPA loads current version)
 * 2. Check if AVAILABLE
 * 3. Modify seat in memory (hold)
 * 4. Save (JPA: UPDATE ... WHERE id=? AND version=?)
 * 5. If version mismatch → retry with exponential backoff
 *
 * Key mechanism:
 * - @Version field in Seat entity (auto-incremented on each update)
 * - JPA throws ObjectOptimisticLockingFailureException on version conflict
 * - RetryPolicy catches and retries with backoff
 *
 * Advantages:
 * - No explicit locks (no lock wait overhead)
 * - Works across multiple instances
 * - Automatic retry reduces client-side complexity
 * - Better performance than pessimistic locks under medium contention
 *
 * Trade-offs:
 * - Wasted work on retries (re-reads, re-computation)
 * - May exhaust retries under extreme contention
 * - Retry overhead (backoff delays)
 *
 * Retry configuration:
 * - Default: 5 attempts, 10ms initial backoff, 2x multiplier, 500ms max
 * - Backoff sequence: 0ms, 10ms, 20ms, 40ms, 80ms
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbOptimisticLockStrategy implements SeatReservationStrategy {

    private final SeatRepository seatRepository;
    private static final int DEFAULT_TTL_SECONDS = 300;

    // Retry policy for optimistic lock conflicts
    private final RetryPolicy retryPolicy = new ExponentialBackoffRetryPolicy(
            RetryConfig.defaultOptimisticLock()
    );

    @Override
    @Transactional
    public HoldResponse holdSeat(HoldRequest request) {
        Long seatId = request.getSeatId();

        try {
            // Execute with retry policy
            return retryPolicy.execute(() -> attemptHold(request));

        } catch (RetryExhaustedException e) {
            // All retry attempts failed due to version conflicts
            log.error("OPTIMISTIC: Retry exhausted for seatId={} after {} attempts",
                    seatId, e.getAttempts());
            throw new SeatConflictException(
                    String.format("Seat reservation failed after %d attempts due to high contention: %d",
                            e.getAttempts(), seatId)
            );
        }
    }

    /**
     * Single attempt to hold a seat (may fail with optimistic lock exception).
     * This method will be retried by RetryPolicy on version conflicts.
     */
    private HoldResponse attemptHold(HoldRequest request) {
        Long seatId = request.getSeatId();

        // 1. Read seat (loads current version)
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> SeatNotFoundException.of(seatId));

        // 2. Check if available (fail fast if not)
        if (!seat.isAvailable()) {
            throw new SeatConflictException("Seat is not available: " + seatId);
        }

        // 3. Prepare hold info
        String holdId = UUID.randomUUID().toString();
        int ttlSeconds = request.getTtlSeconds() != null ? request.getTtlSeconds() : DEFAULT_TTL_SECONDS;
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(ttlSeconds);

        // 4. Modify seat in memory (version unchanged)
        seat.hold(holdId, expiresAt);

        // 5. Save (JPA generates: UPDATE seat SET status=?, hold_id=?, hold_expires_at=?, version=version+1
        //                        WHERE id=? AND version=?)
        //    If another transaction modified the seat, version will mismatch
        //    → ObjectOptimisticLockingFailureException → RetryPolicy will retry
        seatRepository.save(seat);

        log.info("OPTIMISTIC: Seat held successfully: seatId={}, holdId={}", seatId, holdId);

        return HoldResponse.builder()
                .holdId(holdId)
                .seatId(seatId)
                .expiresAt(expiresAt)
                .message("Seat held (DB Optimistic Lock with retry)")
                .build();
    }

    @Override
    public String getStrategyName() {
        return StrategyType.DB_OPTIMISTIC_LOCK.name();
    }

    @Override
    public String getDescription() {
        return "JPA @Version-based optimistic locking with exponential backoff retry " +
                "(max " + retryPolicy.getConfig().getMaxAttempts() + " attempts)";
    }
}
