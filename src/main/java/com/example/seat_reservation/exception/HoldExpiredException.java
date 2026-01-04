package com.example.seat_reservation.exception;

public class HoldExpiredException extends RuntimeException {
    public HoldExpiredException(String message) {
        super(message);
    }

    public static HoldExpiredException of(String holdId) {
        return new HoldExpiredException("Hold expired: " + holdId);
    }
}
