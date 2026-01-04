package com.example.seat_reservation.retry;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * Configuration for retry policy behavior.
 *
 * Purpose: Define retry parameters for handling transient failures
 * (especially optimistic lock conflicts).
 */
@Getter
@Builder
@AllArgsConstructor
public class RetryConfig {

    /**
     * Maximum number of retry attempts (including the initial attempt).
     * Example: maxAttempts=3 means 1 initial + 2 retries.
     */
    private final int maxAttempts;

    /**
     * Initial backoff delay in milliseconds before first retry.
     */
    private final long initialBackoffMs;

    /**
     * Multiplier for exponential backoff.
     * Example: multiplier=2.0 means delays of 10ms, 20ms, 40ms, ...
     */
    private final double multiplier;

    /**
     * Maximum backoff delay in milliseconds (cap for exponential growth).
     */
    private final long maxBackoffMs;

    /**
     * Default configuration for optimistic lock retries.
     * - 5 attempts (1 initial + 4 retries)
     * - Start with 10ms delay
     * - Double each time (exponential)
     * - Cap at 500ms
     */
    public static RetryConfig defaultOptimisticLock() {
        return RetryConfig.builder()
                .maxAttempts(5)
                .initialBackoffMs(10)
                .multiplier(2.0)
                .maxBackoffMs(500)
                .build();
    }

    /**
     * Aggressive retry for high-contention scenarios.
     * - More attempts (7)
     * - Longer backoff to reduce contention
     */
    public static RetryConfig aggressive() {
        return RetryConfig.builder()
                .maxAttempts(7)
                .initialBackoffMs(20)
                .multiplier(2.0)
                .maxBackoffMs(1000)
                .build();
    }

    /**
     * Conservative retry for low-contention scenarios.
     * - Fewer attempts (3)
     * - Faster failure
     */
    public static RetryConfig conservative() {
        return RetryConfig.builder()
                .maxAttempts(3)
                .initialBackoffMs(5)
                .multiplier(1.5)
                .maxBackoffMs(200)
                .build();
    }
}
