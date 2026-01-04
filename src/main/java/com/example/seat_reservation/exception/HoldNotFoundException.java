package com.example.seat_reservation.exception;

public class HoldNotFoundException extends RuntimeException {
    public HoldNotFoundException(String message) {
        super(message);
    }

    public static HoldNotFoundException of(String holdId) {
        return new HoldNotFoundException("Hold not found: " + holdId);
    }
}
