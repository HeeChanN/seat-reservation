package com.example.seat_reservation.exception;

public class SeatConflictException extends RuntimeException {
    public SeatConflictException(String message) {
        super(message);
    }

    public static SeatConflictException alreadyHeld(Long seatId) {
        return new SeatConflictException("Seat already held: " + seatId);
    }

    public static SeatConflictException alreadyConfirmed(Long seatId) {
        return new SeatConflictException("Seat already confirmed: " + seatId);
    }

    public static SeatConflictException lockTimeout(Long seatId) {
        return new SeatConflictException("Lock timeout for seat: " + seatId);
    }
}
