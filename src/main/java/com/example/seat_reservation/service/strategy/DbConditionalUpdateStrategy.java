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
 * DB_CONDITIONAL_UPDATE Strategy - Atomic compare-and-set using WHERE clause
 *
 * Purpose: Lightweight, effective concurrency control using database atomicity
 *
 * Approach:
 * UPDATE seat SET status='HELD', ... WHERE id=? AND status='AVAILABLE'
 *
 * Key mechanism:
 * - Database guarantees atomicity of UPDATE
 * - WHERE clause acts as compare-and-set
 * - affectedRows = 1 means success, 0 means conflict
 *
 * Advantages:
 * - No explicit locks
 * - No lock wait time
 * - Works across multiple instances
 * - Minimal overhead
 *
 * Trade-offs:
 * - Optimistic approach (fail-fast on conflict)
 * - Requires retry logic in client if needed
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbConditionalUpdateStrategy implements SeatReservationStrategy {

    private final SeatRepository seatRepository;
    private static final int DEFAULT_TTL_SECONDS = 300;

    @Override
    @Transactional
    public HoldResponse holdSeat(HoldRequest request) {
        Long seatId = request.getSeatId();

        // Verify seat exists first (fail fast if seat doesn't exist)
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> SeatNotFoundException.of(seatId));

        // Generate hold info
        String holdId = UUID.randomUUID().toString();
        int ttlSeconds = request.getTtlSeconds() != null ? request.getTtlSeconds() : DEFAULT_TTL_SECONDS;
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(ttlSeconds);

        // Atomic compare-and-set: UPDATE ... WHERE status='AVAILABLE'
        int updated = seatRepository.conditionalHoldUpdate(
            seatId,
            SeatStatus.HELD,
            holdId,
            expiresAt
        );

        if (updated == 0) {
            throw new SeatConflictException("Seat is not available: " + seatId);
        }

        log.info("CONDITIONAL: Seat held via conditional update: seatId={}, holdId={}", seatId, holdId);

        return HoldResponse.builder()
                .holdId(holdId)
                .seatId(seatId)
                .expiresAt(expiresAt)
                .message("Seat held (DB Conditional Update)")
                .build();
    }

    @Override
    public String getStrategyName() {
        return StrategyType.DB_CONDITIONAL_UPDATE.name();
    }

    @Override
    public String getDescription() {
        return "Atomic compare-and-set using conditional UPDATE WHERE status='AVAILABLE'";
    }
}
