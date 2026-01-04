package com.example.seat_reservation.service;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.dto.ConfirmRequest;
import com.example.seat_reservation.dto.ConfirmResponse;
import com.example.seat_reservation.exception.HoldExpiredException;
import com.example.seat_reservation.exception.InvalidRequestException;
import com.example.seat_reservation.exception.SeatConflictException;
import com.example.seat_reservation.exception.SeatNotFoundException;
import com.example.seat_reservation.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConfirmService {

    private final SeatRepository seatRepository;

    /**
     * Confirm a held seat
     * Validates that:
     * 1. Seat exists and is HELD
     * 2. Hold ID matches
     * 3. Hold has not expired
     *
     * @param request Confirm request
     * @return Confirm response
     */
    @Transactional
    public ConfirmResponse confirmHold(ConfirmRequest request) {
        Long seatId = request.getSeatId();
        String holdId = request.getHoldId();

        if (holdId == null || holdId.isBlank()) {
            throw InvalidRequestException.invalidParameter("holdId", "Hold ID cannot be empty");
        }

        // Use the atomic confirmUpdate query which validates:
        // - status = HELD
        // - holdId matches
        // - hold not expired (holdExpiresAt > NOW())
        int updated = seatRepository.confirmUpdate(seatId, holdId, LocalDateTime.now());

        if (updated == 0) {
            // Confirmation failed - determine why for better error message
            Seat seat = seatRepository.findById(seatId)
                    .orElseThrow(() -> SeatNotFoundException.of(seatId));

            // Check if hold expired
            if (seat.getStatus() == SeatStatus.HELD &&
                seat.getHoldExpiresAt() != null &&
                seat.getHoldExpiresAt().isBefore(LocalDateTime.now())) {
                throw HoldExpiredException.of(holdId);
            }

            // Check if holdId mismatch
            if (seat.getStatus() == SeatStatus.HELD && !holdId.equals(seat.getHoldId())) {
                throw new SeatConflictException("Hold ID mismatch for seat: " + seatId);
            }

            // Check if already confirmed
            if (seat.getStatus() == SeatStatus.CONFIRMED) {
                throw SeatConflictException.alreadyConfirmed(seatId);
            }

            // Other cases
            throw new SeatConflictException("Cannot confirm seat: " + seatId);
        }

        log.info("Seat confirmed: seatId={}, holdId={}", seatId, holdId);

        return ConfirmResponse.builder()
                .seatId(seatId)
                .holdId(holdId)
                .status("CONFIRMED")
                .message("Seat confirmed successfully")
                .build();
    }
}
