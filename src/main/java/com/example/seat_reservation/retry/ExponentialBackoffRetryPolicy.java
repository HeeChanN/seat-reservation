package com.example.seat_reservation.retry;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.StaleObjectStateException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.function.Supplier;

/**
 * Retry policy with exponential backoff.
 *
 * Purpose: Retry operations with increasing delays between attempts.
 * Designed for handling optimistic lock conflicts (version mismatch).
 *
 * Backoff calculation: delay = min(initialBackoff * (multiplier ^ attempt), maxBackoff)
 *
 * Example with default config:
 * - Attempt 1: No delay (initial try)
 * - Attempt 2: 10ms delay
 * - Attempt 3: 20ms delay
 * - Attempt 4: 40ms delay
 * - Attempt 5: 80ms delay
 */
@Slf4j
@Getter
public class ExponentialBackoffRetryPolicy implements RetryPolicy {

    private final RetryConfig config;

    public ExponentialBackoffRetryPolicy(RetryConfig config) {
        this.config = config;
    }

    @Override
    public <T> T execute(Supplier<T> operation) throws RetryExhaustedException {
        int attempt = 0;
        Throwable lastException = null;

        while (attempt < config.getMaxAttempts()) {
            attempt++;

            try {
                // Apply backoff delay before retry (skip on first attempt)
                if (attempt > 1) {
                    long delay = calculateBackoff(attempt - 1);
                    log.debug("Retry attempt {} after {}ms backoff", attempt, delay);
                    Thread.sleep(delay);
                }

                // Execute the operation
                T result = operation.get();

                if (attempt > 1) {
                    log.info("Operation succeeded on attempt {}/{}", attempt, config.getMaxAttempts());
                }

                return result;

            } catch (ObjectOptimisticLockingFailureException | StaleObjectStateException e) {
                // These are retryable optimistic lock exceptions
                lastException = e;
                log.debug("Optimistic lock conflict on attempt {}/{}: {}",
                        attempt, config.getMaxAttempts(), e.getMessage());

                if (attempt >= config.getMaxAttempts()) {
                    log.warn("Retry exhausted after {} attempts due to optimistic lock conflicts", attempt);
                    break;
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RetryExhaustedException(attempt, e);

            } catch (Exception e) {
                // Non-retryable exceptions: fail immediately
                log.error("Non-retryable exception on attempt {}: {}", attempt, e.getMessage());
                throw e;
            }
        }

        // All retries exhausted
        throw RetryExhaustedException.of(attempt, lastException);
    }

    /**
     * Calculate backoff delay for a given attempt number.
     *
     * @param attemptNumber The attempt number (0-indexed, where 0 is first retry)
     * @return Delay in milliseconds
     */
    private long calculateBackoff(int attemptNumber) {
        double delay = config.getInitialBackoffMs() * Math.pow(config.getMultiplier(), attemptNumber);
        return Math.min((long) delay, config.getMaxBackoffMs());
    }
}
