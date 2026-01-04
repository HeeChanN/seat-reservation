package com.example.seat_reservation.retry;

/**
 * Thrown when all retry attempts have been exhausted.
 *
 * Purpose: Signal that an operation failed after maximum retries,
 * wrapping the last exception encountered.
 */
public class RetryExhaustedException extends RuntimeException {

    private final int attempts;
    private final Throwable lastException;

    public RetryExhaustedException(int attempts, Throwable lastException) {
        super(String.format("Operation failed after %d attempts. Last error: %s",
                attempts, lastException.getMessage()), lastException);
        this.attempts = attempts;
        this.lastException = lastException;
    }

    public int getAttempts() {
        return attempts;
    }

    public Throwable getLastException() {
        return lastException;
    }

    public static RetryExhaustedException of(int attempts, Throwable lastException) {
        return new RetryExhaustedException(attempts, lastException);
    }
}
