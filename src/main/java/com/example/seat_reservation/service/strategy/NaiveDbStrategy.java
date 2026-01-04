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
 * NAIVE_DB Strategy - Baseline with NO concurrency control
 *
 * Purpose: Demonstrate race conditions and data corruption under concurrent access
 *
 * Approach:
 * 1. Read seat (check if AVAILABLE)
 * 2. Update seat to HELD (without WHERE condition on status)
 * 3. Race condition window exists between read and write
 *
 * Expected behavior under contention:
 * - Multiple threads can successfully hold the same seat
 * - Last write wins (data corruption)
 * - Perfect for demonstrating why concurrency control is needed
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NaiveDbStrategy implements SeatReservationStrategy {

    private final SeatRepository seatRepository;
    private static final int DEFAULT_TTL_SECONDS = 300;

    @Override
    @Transactional
    public HoldResponse holdSeat(HoldRequest request) {
        Long seatId = request.getSeatId();

        // Step 1: Read seat and check availability
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> SeatNotFoundException.of(seatId));

        // Check current status (this is a non-atomic check!)
        if (seat.getStatus() != SeatStatus.AVAILABLE) {
            log.warn("NAIVE: Seat {} is not available (status: {})", seatId, seat.getStatus());
            throw SeatConflictException.alreadyHeld(seatId);
        }

        // RACE CONDITION WINDOW: Another thread could update the seat here!

        // Step 2: Generate hold info
        String holdId = UUID.randomUUID().toString();
        int ttlSeconds = request.getTtlSeconds() != null ? request.getTtlSeconds() : DEFAULT_TTL_SECONDS;
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(ttlSeconds);

        // Step 3: Update WITHOUT checking current status
        // This is the naive approach - just update regardless of what happened between read and write
        int updated = seatRepository.naiveHoldUpdate(seatId, SeatStatus.HELD, holdId, expiresAt);

        if (updated == 0) {
            // Shouldn't happen unless seat was deleted
            throw SeatNotFoundException.of(seatId);
        }

        log.info("NAIVE: Seat held (no concurrency control): seatId={}, holdId={}", seatId, holdId);

        return HoldResponse.builder()
                .holdId(holdId)
                .seatId(seatId)
                .expiresAt(expiresAt)
                .message("Seat held (NAIVE - no concurrency control)")
                .build();
    }

    @Override
    public String getStrategyName() {
        return StrategyType.NAIVE_DB.name();
    }

    @Override
    public String getDescription() {
        return "Naive DB update with no concurrency control (demonstrates race conditions)";
    }
}
