package com.example.seat_reservation.exception;

public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message) {
        super(message);
    }

    public static InvalidRequestException missingIdempotencyKey() {
        return new InvalidRequestException("Idempotency-Key header is required");
    }

    public static InvalidRequestException invalidParameter(String paramName, String reason) {
        return new InvalidRequestException("Invalid parameter '" + paramName + "': " + reason);
    }
}
