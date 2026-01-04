package com.example.seat_reservation.exception;

public class SeatNotFoundException extends RuntimeException {
    public SeatNotFoundException(String message) {
        super(message);
    }

    public static SeatNotFoundException of(Long seatId) {
        return new SeatNotFoundException("Seat not found: " + seatId);
    }
}
