package com.example.seat_reservation.service;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.dto.HoldRequest;
import com.example.seat_reservation.dto.HoldResponse;
import com.example.seat_reservation.exception.InvalidRequestException;
import com.example.seat_reservation.exception.SeatConflictException;
import com.example.seat_reservation.exception.SeatNotFoundException;
import com.example.seat_reservation.repository.SeatRepository;
import com.example.seat_reservation.service.strategy.SeatReservationStrategy;
import com.example.seat_reservation.service.strategy.StrategyRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class HoldService {

    private final SeatRepository seatRepository;
    private final StrategyRegistry strategyRegistry;

    /**
     * Hold a seat using the currently active concurrency control strategy
     *
     * The actual implementation is delegated to the active strategy,
     * allowing runtime switching between different concurrency approaches.
     *
     * @param request Hold request
     * @return Hold response with holdId and expiration
     */
    @Transactional
    public HoldResponse holdSeat(HoldRequest request) {
        // Delegate to the currently active strategy
        SeatReservationStrategy strategy = strategyRegistry.getCurrentStrategy();
        log.debug("Using strategy: {}", strategy.getStrategyName());

        return strategy.holdSeat(request);
    }

    /**
     * Cancel a hold
     *
     * @param seatId Seat ID
     * @param holdId Hold ID to cancel
     */
    @Transactional
    public void cancelHold(Long seatId, String holdId) {
        if (holdId == null || holdId.isBlank()) {
            throw InvalidRequestException.invalidParameter("holdId", "Hold ID cannot be empty");
        }

        int updated = seatRepository.cancelUpdate(seatId, holdId);

        if (updated == 0) {
            // Either seat doesn't exist, not held, or holdId mismatch
            Seat seat = seatRepository.findById(seatId)
                    .orElseThrow(() -> SeatNotFoundException.of(seatId));

            if (seat.getStatus() != SeatStatus.HELD) {
                throw new SeatConflictException("Seat is not held: " + seatId);
            }

            if (!holdId.equals(seat.getHoldId())) {
                throw new SeatConflictException("Hold ID mismatch for seat: " + seatId);
            }
        }

        log.info("Hold cancelled: seatId={}, holdId={}", seatId, holdId);
    }
}
