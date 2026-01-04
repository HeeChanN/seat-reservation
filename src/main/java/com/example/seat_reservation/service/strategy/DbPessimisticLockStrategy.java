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

/**
 * DB_PESSIMISTIC_LOCK Strategy - SELECT FOR UPDATE
 *
 * Purpose: Strong consistency via database row-level locking
 *
 * Approach:
 * 1. BEGIN TRANSACTION
 * 2. SELECT ... FOR UPDATE (acquires exclusive lock on row)
 * 3. Check seat status
 * 4. Update seat to HELD
 * 5. COMMIT (releases lock)
 *
 * Key mechanism:
 * - SELECT FOR UPDATE acquires exclusive lock (other transactions wait)
 * - Lock held until transaction commits/rolls back
 * - Guarantees serializable access to the seat
 *
 * Advantages:
 * - Strong consistency guarantees
 * - Works across multiple instances
 * - No race conditions possible
 *
 * Trade-offs:
 * - Lock contention under high load
 * - Other threads/transactions wait (observable in metrics)
 * - Potential for deadlocks if not careful
 * - Longer transaction time
 *
 * Important:
 * - Must be used within @Transactional
 * - Lock timeout controlled by DB settings (innodb_lock_wait_timeout)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbPessimisticLockStrategy implements SeatReservationStrategy {

    private final SeatRepository seatRepository;
    private static final int DEFAULT_TTL_SECONDS = 300;

    @Override
    @Transactional
    public HoldResponse holdSeat(HoldRequest request) {
        Long seatId = request.getSeatId();

        // SELECT ... FOR UPDATE - acquires exclusive row lock
        // Other transactions trying to lock this seat will WAIT
        Seat seat = seatRepository.findByIdForUpdate(seatId)
                .orElseThrow(() -> SeatNotFoundException.of(seatId));

        log.debug("PESSIMISTIC: Acquired lock on seat {}", seatId);

        // Now we have exclusive access - check availability
        if (seat.getStatus() != SeatStatus.AVAILABLE) {
            log.warn("PESSIMISTIC: Seat {} is not available (status: {})", seatId, seat.getStatus());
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

        // Update the seat (we already have the lock, so this is safe)
        seat.hold(holdId, expiresAt);
        seatRepository.save(seat);

        log.info("PESSIMISTIC: Seat held via SELECT FOR UPDATE: seatId={}, holdId={}", seatId, holdId);

        // Lock is released when transaction commits (method exits)

        return HoldResponse.builder()
                .holdId(holdId)
                .seatId(seatId)
                .expiresAt(expiresAt)
                .message("Seat held (DB Pessimistic Lock)")
                .build();
    }

    @Override
    public String getStrategyName() {
        return StrategyType.DB_PESSIMISTIC_LOCK.name();
    }

    @Override
    public String getDescription() {
        return "Database pessimistic locking using SELECT FOR UPDATE";
    }
}
