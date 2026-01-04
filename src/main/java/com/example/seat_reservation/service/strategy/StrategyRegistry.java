package com.example.seat_reservation.service.strategy;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Registry for managing and switching between seat reservation strategies at runtime
 *
 * Uses AtomicReference for thread-safe strategy switching without locking overhead
 */
@Slf4j
@Component
public class StrategyRegistry {

    private final Map<StrategyType, SeatReservationStrategy> strategies;
    private final AtomicReference<StrategyType> currentStrategyType;

    public StrategyRegistry(
            NaiveDbStrategy naiveDbStrategy,
            JvmReentrantLockStrategy jvmReentrantLockStrategy,
            DbConditionalUpdateStrategy dbConditionalUpdateStrategy,
            DbPessimisticLockStrategy dbPessimisticLockStrategy,
            DbOptimisticLockStrategy dbOptimisticLockStrategy
    ) {
        this.strategies = new EnumMap<>(StrategyType.class);
        this.strategies.put(StrategyType.NAIVE_DB, naiveDbStrategy);
        this.strategies.put(StrategyType.JVM_REENTRANT_LOCK_DB, jvmReentrantLockStrategy);
        this.strategies.put(StrategyType.DB_CONDITIONAL_UPDATE, dbConditionalUpdateStrategy);
        this.strategies.put(StrategyType.DB_PESSIMISTIC_LOCK, dbPessimisticLockStrategy);
        this.strategies.put(StrategyType.DB_OPTIMISTIC_LOCK, dbOptimisticLockStrategy);

        // Default to DB_CONDITIONAL_UPDATE (safest general-purpose strategy)
        this.currentStrategyType = new AtomicReference<>(StrategyType.DB_CONDITIONAL_UPDATE);

        log.info("StrategyRegistry initialized with {} strategies, default: {}",
                 strategies.size(), currentStrategyType.get());
    }

    /**
     * Get the currently active strategy
     * Thread-safe via AtomicReference
     */
    public SeatReservationStrategy getCurrentStrategy() {
        StrategyType type = currentStrategyType.get();
        return strategies.get(type);
    }

    /**
     * Get current strategy type
     */
    public StrategyType getCurrentStrategyType() {
        return currentStrategyType.get();
    }

    /**
     * Switch to a different strategy at runtime
     * Thread-safe and lock-free
     *
     * @param strategyType The strategy to switch to
     */
    public void switchStrategy(StrategyType strategyType) {
        if (!strategies.containsKey(strategyType)) {
            throw new IllegalArgumentException("Strategy not registered: " + strategyType);
        }

        StrategyType oldStrategy = currentStrategyType.getAndSet(strategyType);
        log.info("Strategy switched: {} -> {}", oldStrategy, strategyType);
    }

    /**
     * Get a specific strategy by type (for testing/experiments)
     */
    public SeatReservationStrategy getStrategy(StrategyType type) {
        SeatReservationStrategy strategy = strategies.get(type);
        if (strategy == null) {
            throw new IllegalArgumentException("Strategy not found: " + type);
        }
        return strategy;
    }

    /**
     * Get all available strategies
     */
    public Map<StrategyType, SeatReservationStrategy> getAllStrategies() {
        return Map.copyOf(strategies);
    }
}
