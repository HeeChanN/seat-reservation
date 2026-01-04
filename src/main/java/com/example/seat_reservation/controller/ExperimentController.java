package com.example.seat_reservation.controller;

import com.example.seat_reservation.dto.ApiResponse;
import com.example.seat_reservation.experiment.ExperimentConfig;
import com.example.seat_reservation.experiment.ExperimentReport;
import com.example.seat_reservation.experiment.ExperimentRunner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/experiments")
@RequiredArgsConstructor
@Tag(name = "Experiments", description = "Run concurrency experiments and compare strategies")
public class ExperimentController {

    private final ExperimentRunner experimentRunner;

    @PostMapping("/run")
    @Operation(
        summary = "Run a concurrency experiment",
        description = """
            Executes a concurrent load test with the specified configuration.

            **Key Parameters:**
            - `threads`: Number of concurrent users
            - `requestsPerThread`: Requests per user
            - `hotSeatRatio`: Percentage of seats to create contention (0.0-1.0)
            - `confirmRatio`: Percentage of holds to confirm (0.0-1.0)
            - `strategyName`: Strategy to use (optional, uses current if not specified)

            **Example Scenarios:**
            1. High contention: threads=200, hotSeatRatio=0.1 (10% hot seats)
            2. Low contention: threads=50, hotSeatRatio=0.5 (50% hot seats)
            3. Mixed load: threads=100, confirmRatio=0.8 (80% confirms)

            **Report includes:**
            - Success/conflict/timeout counts
            - Latency percentiles (p50, p95, p99)
            - Throughput (holds/second)
            - Strategy used
            """
    )
    public ResponseEntity<ApiResponse<ExperimentReport>> runExperiment(
            @Valid @RequestBody ExperimentConfig config) {

        log.info("Running experiment: {}", config);

        ExperimentReport report = experimentRunner.runExperiment(config);

        return ResponseEntity.ok(ApiResponse.success(report));
    }

    @PostMapping("/quick")
    @Operation(
        summary = "Run a quick experiment with default settings",
        description = "Runs a fast experiment to quickly compare strategies. " +
                      "Uses moderate load (50 threads, 10 requests each) with 20% hot seats."
    )
    public ResponseEntity<ApiResponse<ExperimentReport>> runQuickExperiment(
            @RequestParam Long showId,
            @RequestParam(required = false) String strategyName) {

        ExperimentConfig config = ExperimentConfig.builder()
                .showId(showId)
                .threads(50)
                .requestsPerThread(10)
                .totalSeats(50)
                .hotSeatRatio(0.2)
                .confirmRatio(0.8)
                .ttlSeconds(300)
                .strategyName(strategyName)
                .build();

        log.info("Running quick experiment for showId={}, strategy={}", showId, strategyName);

        ExperimentReport report = experimentRunner.runExperiment(config);

        return ResponseEntity.ok(ApiResponse.success(report));
    }
}
