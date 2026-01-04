package com.example.seat_reservation.service.strategy;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.dto.HoldRequest;
import com.example.seat_reservation.dto.HoldResponse;
import com.example.seat_reservation.exception.SeatConflictException;
import com.example.seat_reservation.exception.SeatNotFoundException;
import com.example.seat_reservation.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * JVM_REENTRANT_LOCK_DB Strategy - Per-seat ReentrantLock + DB update
 *
 * Purpose: Demonstrate JVM-level locking (works only in single instance)
 *
 * Approach:
 * 1. Acquire ReentrantLock for specific seatId (with timeout)
 * 2. Read and validate seat status
 * 3. Update seat to HELD
 * 4. Release lock
 *
 * Key mechanism:
 * - ConcurrentHashMap<Long, ReentrantLock> for per-seat locks
 * - tryLock(timeout) to avoid indefinite blocking
 * - Lock is released in finally block
 *
 * Advantages:
 * - Fine-grained locking (per seat)
 * - Configurable timeout
 * - Low latency (no DB lock wait)
 *
 * Critical limitation:
 * - ONLY works in single-instance deployments
 * - Breaks in multi-instance/distributed environments
 * - Perfect for demonstrating single-instance vs distributed trade-offs
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JvmReentrantLockStrategy implements SeatReservationStrategy {

    private final SeatRepository seatRepository;
    private final ConcurrentHashMap<Long, ReentrantLock> seatLocks = new ConcurrentHashMap<>();
    private static final int DEFAULT_TTL_SECONDS = 300;
    private static final long LOCK_TIMEOUT_MS = 3000; // 3 seconds

    @Override
    @Transactional
    public HoldResponse holdSeat(HoldRequest request) {
        Long seatId = request.getSeatId();

        // Get or create lock for this seat
        ReentrantLock lock = seatLocks.computeIfAbsent(seatId, k -> new ReentrantLock());

        boolean acquired = false;
        try {
            // Try to acquire lock with timeout
            acquired = lock.tryLock(LOCK_TIMEOUT_MS, TimeUnit.MILLISECONDS);

            if (!acquired) {
                log.warn("JVM_LOCK: Failed to acquire lock for seat {} within {}ms", seatId, LOCK_TIMEOUT_MS);
                throw SeatConflictException.lockTimeout(seatId);
            }

            log.debug("JVM_LOCK: Acquired lock for seat {}", seatId);

            // Now we have exclusive access to this seat (within this JVM)
            Seat seat = seatRepository.findById(seatId)
                    .orElseThrow(() -> SeatNotFoundException.of(seatId));

            // Check availability under lock
            if (seat.getStatus() != SeatStatus.AVAILABLE) {
                if (seat.getStatus() == SeatStatus.HELD) {
                    throw SeatConflictException.alreadyHeld(seatId);
                } else if (seat.getStatus() == SeatStatus.CONFIRMED) {
                    throw SeatConflictException.alreadyConfirmed(seatId);
                } else {
                    throw new SeatConflictException("Seat is not available: " + seatId);
                }
            }

            // Generate hold info
            String holdId = UUID.randomUUID().toString();
            int ttlSeconds = request.getTtlSeconds() != null ? request.getTtlSeconds() : DEFAULT_TTL_SECONDS;
            LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(ttlSeconds);

            // Update seat (using conditional update for additional safety)
            int updated = seatRepository.conditionalHoldUpdate(
                seatId,
                SeatStatus.HELD,
                holdId,
                expiresAt
            );

            if (updated == 0) {
                // Shouldn't happen under lock, but handle anyway
                throw new SeatConflictException("Failed to update seat: " + seatId);
            }

            log.info("JVM_LOCK: Seat held via ReentrantLock: seatId={}, holdId={}", seatId, holdId);

            return HoldResponse.builder()
                    .holdId(holdId)
                    .seatId(seatId)
                    .expiresAt(expiresAt)
                    .message("Seat held (JVM ReentrantLock)")
                    .build();

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("JVM_LOCK: Interrupted while acquiring lock for seat {}", seatId, e);
            throw new SeatConflictException("Lock acquisition interrupted for seat: " + seatId);
        } finally {
            if (acquired) {
                lock.unlock();
                log.debug("JVM_LOCK: Released lock for seat {}", seatId);
            }
        }
    }

    @Override
    public String getStrategyName() {
        return StrategyType.JVM_REENTRANT_LOCK_DB.name();
    }

    @Override
    public String getDescription() {
        return "Per-seat ReentrantLock with timeout (single-instance only)";
    }

    /**
     * Get current lock count (for monitoring/debugging)
     */
    public int getLockCount() {
        return seatLocks.size();
    }

    /**
     * Clear unused locks (optional cleanup, e.g., via scheduled job)
     */
    public void clearUnusedLocks() {
        seatLocks.entrySet().removeIf(entry -> !entry.getValue().isLocked());
        log.info("JVM_LOCK: Cleared unused locks, remaining: {}", seatLocks.size());
    }
}
