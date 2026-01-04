package com.example.seat_reservation.experiment;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Report of experiment results
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExperimentReport {

    // Experiment metadata
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private long durationMs;
    private String strategyUsed;
    private ExperimentConfig config;

    // Hold operation results
    private int holdAttempts;
    private int holdSuccess;
    private int holdConflict;
    private int holdTimeout;
    private int holdError;

    // Confirm operation results
    private int confirmAttempts;
    private int confirmSuccess;
    private int confirmExpired;
    private int confirmError;

    // Latency metrics (milliseconds)
    private LatencyStats holdLatency;
    private LatencyStats confirmLatency;

    // Invariant violations (should be 0 for correct implementations)
    private int oversoldSeats;  // Seats with multiple successful holds
    private int totalViolations;

    // Additional stats
    private double holdSuccessRate;
    private double confirmSuccessRate;
    private double throughputHoldsPerSecond;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LatencyStats {
        private double min;
        private double max;
        private double mean;
        private double p50;
        private double p95;
        private double p99;
    }

    /**
     * Calculate derived metrics after experiment completes
     */
    public void calculateDerivedMetrics() {
        // Success rates
        if (holdAttempts > 0) {
            holdSuccessRate = (double) holdSuccess / holdAttempts;
        }
        if (confirmAttempts > 0) {
            confirmSuccessRate = (double) confirmSuccess / confirmAttempts;
        }

        // Throughput
        if (durationMs > 0) {
            throughputHoldsPerSecond = (holdAttempts * 1000.0) / durationMs;
        }

        // Total violations
        totalViolations = oversoldSeats;
    }
}
