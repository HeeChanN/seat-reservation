package com.example.seat_reservation.retry;

import java.util.function.Supplier;

/**
 * Retry policy abstraction for handling transient failures.
 *
 * Purpose: Encapsulate retry logic with configurable backoff strategies.
 *
 * Typical usage:
 * <pre>
 * RetryPolicy policy = new ExponentialBackoffRetryPolicy(RetryConfig.defaultOptimisticLock());
 * Result result = policy.execute(() -> someOperationThatMightFail());
 * </pre>
 */
public interface RetryPolicy {

    /**
     * Execute an operation with retry logic.
     *
     * @param operation The operation to execute (may throw exceptions)
     * @param <T> Return type of the operation
     * @return Result of successful execution
     * @throws RetryExhaustedException if all retry attempts fail
     */
    <T> T execute(Supplier<T> operation) throws RetryExhaustedException;

    /**
     * Get the configuration used by this retry policy.
     */
    RetryConfig getConfig();
}
