package com.example.seat_reservation.experiment;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Configuration for a concurrency experiment
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExperimentConfig {

    /**
     * Show ID to run experiment on
     */
    private Long showId;

    /**
     * Number of concurrent threads (simulated users)
     */
    @Builder.Default
    private int threads = 100;

    /**
     * Number of hold attempts per thread
     */
    @Builder.Default
    private int requestsPerThread = 10;

    /**
     * Total number of seats available
     * Should match the number of seats initialized for the show
     */
    @Builder.Default
    private int totalSeats = 50;

    /**
     * Percentage of "hot" seats (0.0 to 1.0)
     * Hot seats are targeted by multiple threads to create contention
     * Example: 0.2 means 20% of seats will receive 80% of requests
     */
    @Builder.Default
    private double hotSeatRatio = 0.2;

    /**
     * Percentage of successful holds to confirm (0.0 to 1.0)
     * Example: 0.8 means 80% of successful holds will attempt confirmation
     */
    @Builder.Default
    private double confirmRatio = 0.8;

    /**
     * TTL for holds in seconds
     */
    @Builder.Default
    private int ttlSeconds = 300;

    /**
     * Random seed for reproducibility
     * Same seed + same config = same experiment results
     */
    @Builder.Default
    private long seed = System.currentTimeMillis();

    /**
     * Strategy to use for this experiment
     * If null, uses currently active strategy
     */
    private String strategyName;
}
