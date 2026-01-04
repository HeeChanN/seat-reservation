package com.example.seat_reservation.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * Service for recording metrics using Micrometer
 */
@Slf4j
@Service
public class MetricsService {

    private final MeterRegistry meterRegistry;

    // Hold operation counters
    private final Counter holdSuccessCounter;
    private final Counter holdConflictCounter;
    private final Counter holdTimeoutCounter;
    private final Counter holdErrorCounter;

    // Confirm operation counters
    private final Counter confirmSuccessCounter;
    private final Counter confirmExpiredCounter;
    private final Counter confirmErrorCounter;

    // Latency timers
    private final Timer holdLatencyTimer;
    private final Timer confirmLatencyTimer;

    public MetricsService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;

        // Initialize counters
        this.holdSuccessCounter = Counter.builder("seat.hold.success")
                .description("Number of successful hold operations")
                .register(meterRegistry);

        this.holdConflictCounter = Counter.builder("seat.hold.conflict")
                .description("Number of hold conflicts (seat already held/confirmed)")
                .register(meterRegistry);

        this.holdTimeoutCounter = Counter.builder("seat.hold.timeout")
                .description("Number of hold timeouts (lock acquisition timeout)")
                .register(meterRegistry);

        this.holdErrorCounter = Counter.builder("seat.hold.error")
                .description("Number of hold errors (unexpected exceptions)")
                .register(meterRegistry);

        this.confirmSuccessCounter = Counter.builder("seat.confirm.success")
                .description("Number of successful confirm operations")
                .register(meterRegistry);

        this.confirmExpiredCounter = Counter.builder("seat.confirm.expired")
                .description("Number of confirm attempts on expired holds")
                .register(meterRegistry);

        this.confirmErrorCounter = Counter.builder("seat.confirm.error")
                .description("Number of confirm errors (unexpected exceptions)")
                .register(meterRegistry);

        // Initialize timers
        this.holdLatencyTimer = Timer.builder("seat.hold.latency")
                .description("Latency of hold operations")
                .register(meterRegistry);

        this.confirmLatencyTimer = Timer.builder("seat.confirm.latency")
                .description("Latency of confirm operations")
                .register(meterRegistry);
    }

    // Hold metrics
    public void recordHoldSuccess() {
        holdSuccessCounter.increment();
    }

    public void recordHoldConflict() {
        holdConflictCounter.increment();
    }

    public void recordHoldTimeout() {
        holdTimeoutCounter.increment();
    }

    public void recordHoldError() {
        holdErrorCounter.increment();
    }

    public void recordHoldLatency(long nanos) {
        holdLatencyTimer.record(nanos, TimeUnit.NANOSECONDS);
    }

    // Confirm metrics
    public void recordConfirmSuccess() {
        confirmSuccessCounter.increment();
    }

    public void recordConfirmExpired() {
        confirmExpiredCounter.increment();
    }

    public void recordConfirmError() {
        confirmErrorCounter.increment();
    }

    public void recordConfirmLatency(long nanos) {
        confirmLatencyTimer.record(nanos, TimeUnit.NANOSECONDS);
    }

    /**
     * Record a hold operation with latency tracking
     */
    public <T> T recordHold(HoldOperation<T> operation) {
        long start = System.nanoTime();
        try {
            T result = operation.execute();
            recordHoldSuccess();
            recordHoldLatency(System.nanoTime() - start);
            return result;
        } catch (RuntimeException e) {
            recordHoldLatency(System.nanoTime() - start);

            if (e.getMessage() != null && e.getMessage().contains("timeout")) {
                recordHoldTimeout();
            } else if (e.getMessage() != null &&
                      (e.getMessage().contains("held") || e.getMessage().contains("confirmed"))) {
                recordHoldConflict();
            } else {
                recordHoldError();
            }
            throw e;
        } catch (Exception e) {
            recordHoldLatency(System.nanoTime() - start);
            recordHoldError();
            throw new RuntimeException(e);
        }
    }

    /**
     * Record a confirm operation with latency tracking
     */
    public <T> T recordConfirm(ConfirmOperation<T> operation) {
        long start = System.nanoTime();
        try {
            T result = operation.execute();
            recordConfirmSuccess();
            recordConfirmLatency(System.nanoTime() - start);
            return result;
        } catch (RuntimeException e) {
            recordConfirmLatency(System.nanoTime() - start);

            if (e.getMessage() != null && e.getMessage().contains("expired")) {
                recordConfirmExpired();
            } else {
                recordConfirmError();
            }
            throw e;
        } catch (Exception e) {
            recordConfirmLatency(System.nanoTime() - start);
            recordConfirmError();
            throw new RuntimeException(e);
        }
    }

    @FunctionalInterface
    public interface HoldOperation<T> {
        T execute() throws Exception;
    }

    @FunctionalInterface
    public interface ConfirmOperation<T> {
        T execute() throws Exception;
    }
}
