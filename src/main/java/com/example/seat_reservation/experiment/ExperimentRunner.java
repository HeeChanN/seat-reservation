package com.example.seat_reservation.experiment;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.dto.ConfirmRequest;
import com.example.seat_reservation.dto.ConfirmResponse;
import com.example.seat_reservation.dto.HoldRequest;
import com.example.seat_reservation.dto.HoldResponse;
import com.example.seat_reservation.exception.HoldExpiredException;
import com.example.seat_reservation.exception.SeatConflictException;
import com.example.seat_reservation.repository.SeatRepository;
import com.example.seat_reservation.service.ConfirmService;
import com.example.seat_reservation.service.strategy.SeatReservationStrategy;
import com.example.seat_reservation.service.strategy.StrategyRegistry;
import com.example.seat_reservation.service.strategy.StrategyType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Orchestrates concurrent load tests to compare strategy performance
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExperimentRunner {

    private final StrategyRegistry strategyRegistry;
    private final ConfirmService confirmService;
    private final SeatRepository seatRepository;

    /**
     * Run a concurrency experiment with the given configuration
     */
    public ExperimentReport runExperiment(ExperimentConfig config) {
        log.info("Starting experiment: threads={}, requestsPerThread={}, strategy={}",
                 config.getThreads(), config.getRequestsPerThread(), config.getStrategyName());

        // Switch strategy if specified
        SeatReservationStrategy strategy;
        if (config.getStrategyName() != null) {
            StrategyType type = StrategyType.valueOf(config.getStrategyName());
            strategyRegistry.switchStrategy(type);
            strategy = strategyRegistry.getCurrentStrategy();
        } else {
            strategy = strategyRegistry.getCurrentStrategy();
        }

        LocalDateTime startTime = LocalDateTime.now();
        long startMs = System.currentTimeMillis();

        // Result tracking
        ExperimentResult result = new ExperimentResult();

        // Thread pool for concurrent execution
        ExecutorService executor = Executors.newFixedThreadPool(config.getThreads());
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(config.getThreads());

        // Get list of available seats
        List<Long> seatIds = getAvailableSeats(config.getShowId());
        if (seatIds.isEmpty()) {
            throw new IllegalStateException("No available seats for show: " + config.getShowId());
        }

        log.info("Found {} available seats", seatIds.size());

        // Create seat selector with hot seat distribution
        SeatSelector seatSelector = new SeatSelector(seatIds, config.getHotSeatRatio(), config.getSeed());

        // Launch worker threads
        for (int i = 0; i < config.getThreads(); i++) {
            executor.submit(() -> {
                try {
                    // Wait for all threads to be ready
                    startLatch.await();

                    // Run requests for this thread
                    runWorker(config, strategy, seatSelector, result);

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.error("Worker interrupted", e);
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        // Start all threads simultaneously
        startLatch.countDown();

        try {
            // Wait for all threads to complete
            doneLatch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Experiment interrupted", e);
        } finally {
            executor.shutdown();
        }

        long endMs = System.currentTimeMillis();
        LocalDateTime endTime = LocalDateTime.now();

        // Build report
        ExperimentReport report = buildReport(startTime, endTime, endMs - startMs, strategy, config, result);

        log.info("Experiment completed: duration={}ms, holdSuccess={}, holdConflict={}, confirmSuccess={}",
                 report.getDurationMs(), report.getHoldSuccess(), report.getHoldConflict(), report.getConfirmSuccess());

        return report;
    }

    /**
     * Worker thread logic
     */
    private void runWorker(ExperimentConfig config, SeatReservationStrategy strategy,
                          SeatSelector seatSelector, ExperimentResult result) {
        Random random = new Random();

        for (int i = 0; i < config.getRequestsPerThread(); i++) {
            // Select a seat
            Long seatId = seatSelector.selectSeat();

            // Attempt to hold
            HoldRequest holdRequest = HoldRequest.builder()
                    .seatId(seatId)
                    .ttlSeconds(config.getTtlSeconds())
                    .build();

            long holdStart = System.nanoTime();
            HoldResponse holdResponse = null;
            boolean holdSucceeded = false;

            try {
                holdResponse = strategy.holdSeat(holdRequest);
                holdSucceeded = true;
                result.recordHoldSuccess();
                result.recordHoldLatency(System.nanoTime() - holdStart);
            } catch (SeatConflictException e) {
                if (e.getMessage().contains("timeout")) {
                    result.recordHoldTimeout();
                } else {
                    result.recordHoldConflict();
                }
                result.recordHoldLatency(System.nanoTime() - holdStart);
            } catch (Exception e) {
                result.recordHoldError();
                result.recordHoldLatency(System.nanoTime() - holdStart);
                log.error("Hold error: seatId={}", seatId, e);
            }

            // Confirm if hold succeeded and random confirms
            if (holdSucceeded && random.nextDouble() < config.getConfirmRatio()) {
                ConfirmRequest confirmRequest = ConfirmRequest.builder()
                        .seatId(seatId)
                        .holdId(holdResponse.getHoldId())
                        .build();

                long confirmStart = System.nanoTime();

                try {
                    confirmService.confirmHold(confirmRequest);
                    result.recordConfirmSuccess();
                    result.recordConfirmLatency(System.nanoTime() - confirmStart);
                } catch (HoldExpiredException e) {
                    result.recordConfirmExpired();
                    result.recordConfirmLatency(System.nanoTime() - confirmStart);
                } catch (Exception e) {
                    result.recordConfirmError();
                    result.recordConfirmLatency(System.nanoTime() - confirmStart);
                    log.error("Confirm error: seatId={}, holdId={}", seatId, holdResponse.getHoldId(), e);
                }
            }
        }
    }

    /**
     * Get available seats for a show
     */
    private List<Long> getAvailableSeats(Long showId) {
        return seatRepository.findByShowIdAndStatus(showId, SeatStatus.AVAILABLE)
                .stream()
                .map(Seat::getId)
                .collect(Collectors.toList());
    }

    /**
     * Build the experiment report
     */
    private ExperimentReport buildReport(LocalDateTime startTime, LocalDateTime endTime, long durationMs,
                                         SeatReservationStrategy strategy, ExperimentConfig config,
                                         ExperimentResult result) {

        ExperimentReport report = ExperimentReport.builder()
                .startTime(startTime)
                .endTime(endTime)
                .durationMs(durationMs)
                .strategyUsed(strategy.getStrategyName())
                .config(config)
                .holdAttempts(result.getHoldAttempts())
                .holdSuccess(result.holdSuccess.get())
                .holdConflict(result.holdConflict.get())
                .holdTimeout(result.holdTimeout.get())
                .holdError(result.holdError.get())
                .confirmAttempts(result.getConfirmAttempts())
                .confirmSuccess(result.confirmSuccess.get())
                .confirmExpired(result.confirmExpired.get())
                .confirmError(result.confirmError.get())
                .holdLatency(calculateLatencyStats(result.holdLatencies))
                .confirmLatency(calculateLatencyStats(result.confirmLatencies))
                .oversoldSeats(0) // TODO: Implement oversold detection
                .build();

        report.calculateDerivedMetrics();

        return report;
    }

    /**
     * Calculate latency percentiles
     */
    private ExperimentReport.LatencyStats calculateLatencyStats(List<Long> latenciesNanos) {
        if (latenciesNanos.isEmpty()) {
            return ExperimentReport.LatencyStats.builder().build();
        }

        List<Long> sorted = new ArrayList<>(latenciesNanos);
        Collections.sort(sorted);

        double[] latenciesMs = sorted.stream()
                .mapToDouble(ns -> ns / 1_000_000.0)
                .toArray();

        return ExperimentReport.LatencyStats.builder()
                .min(latenciesMs[0])
                .max(latenciesMs[latenciesMs.length - 1])
                .mean(Arrays.stream(latenciesMs).average().orElse(0))
                .p50(percentile(latenciesMs, 0.50))
                .p95(percentile(latenciesMs, 0.95))
                .p99(percentile(latenciesMs, 0.99))
                .build();
    }

    private double percentile(double[] sorted, double percentile) {
        int index = (int) Math.ceil(percentile * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(index, sorted.length - 1))];
    }

    /**
     * Thread-safe result collector
     */
    private static class ExperimentResult {
        private final AtomicInteger holdSuccess = new AtomicInteger(0);
        private final AtomicInteger holdConflict = new AtomicInteger(0);
        private final AtomicInteger holdTimeout = new AtomicInteger(0);
        private final AtomicInteger holdError = new AtomicInteger(0);

        private final AtomicInteger confirmSuccess = new AtomicInteger(0);
        private final AtomicInteger confirmExpired = new AtomicInteger(0);
        private final AtomicInteger confirmError = new AtomicInteger(0);

        private final List<Long> holdLatencies = new CopyOnWriteArrayList<>();
        private final List<Long> confirmLatencies = new CopyOnWriteArrayList<>();

        void recordHoldSuccess() { holdSuccess.incrementAndGet(); }
        void recordHoldConflict() { holdConflict.incrementAndGet(); }
        void recordHoldTimeout() { holdTimeout.incrementAndGet(); }
        void recordHoldError() { holdError.incrementAndGet(); }
        void recordHoldLatency(long nanos) { holdLatencies.add(nanos); }

        void recordConfirmSuccess() { confirmSuccess.incrementAndGet(); }
        void recordConfirmExpired() { confirmExpired.incrementAndGet(); }
        void recordConfirmError() { confirmError.incrementAndGet(); }
        void recordConfirmLatency(long nanos) { confirmLatencies.add(nanos); }

        int getHoldAttempts() {
            return holdSuccess.get() + holdConflict.get() + holdTimeout.get() + holdError.get();
        }

        int getConfirmAttempts() {
            return confirmSuccess.get() + confirmExpired.get() + confirmError.get();
        }
    }

    /**
     * Seat selector with hot seat distribution
     */
    private static class SeatSelector {
        private final List<Long> hotSeats;
        private final List<Long> coldSeats;
        private final Random random;

        SeatSelector(List<Long> allSeats, double hotSeatRatio, long seed) {
            this.random = new Random(seed);

            int hotSeatCount = (int) (allSeats.size() * hotSeatRatio);
            List<Long> shuffled = new ArrayList<>(allSeats);
            Collections.shuffle(shuffled, new Random(seed));

            this.hotSeats = shuffled.subList(0, Math.min(hotSeatCount, shuffled.size()));
            this.coldSeats = shuffled.subList(hotSeats.size(), shuffled.size());
        }

        Long selectSeat() {
            // 80% chance to select from hot seats (if any exist)
            if (!hotSeats.isEmpty() && random.nextDouble() < 0.8) {
                return hotSeats.get(random.nextInt(hotSeats.size()));
            } else if (!coldSeats.isEmpty()) {
                return coldSeats.get(random.nextInt(coldSeats.size()));
            } else if (!hotSeats.isEmpty()) {
                return hotSeats.get(random.nextInt(hotSeats.size()));
            }
            throw new IllegalStateException("No seats available");
        }
    }
}
