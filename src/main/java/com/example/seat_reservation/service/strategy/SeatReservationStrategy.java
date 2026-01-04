package com.example.seat_reservation.service.strategy;

import com.example.seat_reservation.dto.HoldRequest;
import com.example.seat_reservation.dto.HoldResponse;

/**
 * Strategy interface for seat reservation concurrency control
 *
 * All strategies must implement the same interface so they can be swapped at runtime
 * without changing the API contract or experiment runner.
 *
 * Key principle: Same input → Same output format (regardless of internal implementation)
 */
public interface SeatReservationStrategy {

    /**
     * Attempt to hold a seat with the concurrency control mechanism
     * specific to this strategy
     *
     * @param request Hold request containing seatId and TTL
     * @return Hold response with holdId and expiration time
     * @throws SeatConflictException if seat is already held/confirmed
     * @throws SeatNotFoundException if seat doesn't exist
     */
    HoldResponse holdSeat(HoldRequest request);

    /**
     * Get the strategy name/type
     * Used for logging, metrics, and experiment reports
     *
     * @return Strategy identifier (e.g., "NAIVE_DB", "DB_PESSIMISTIC_LOCK")
     */
    String getStrategyName();

    /**
     * Get a human-readable description of this strategy's approach
     *
     * @return Description of the concurrency control mechanism
     */
    String getDescription();
}
