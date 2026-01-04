package com.example.seat_reservation.service.strategy;

/**
 * Enum for available concurrency control strategies
 */
public enum StrategyType {
    /**
     * Baseline: No concurrency control
     * Demonstrates race conditions and data corruption
     */
    NAIVE_DB("Naive DB Update (No Concurrency Control)"),

    /**
     * JVM-level locking using ReentrantLock per seat
     * Works only in single-instance deployments
     */
    JVM_REENTRANT_LOCK_DB("JVM ReentrantLock + DB"),

    /**
     * Database-level atomic compare-and-set using conditional UPDATE
     * Lightweight and effective for moderate contention
     */
    DB_CONDITIONAL_UPDATE("DB Conditional UPDATE"),

    /**
     * Database pessimistic locking using SELECT FOR UPDATE
     * Ensures strong consistency but may have lock contention
     */
    DB_PESSIMISTIC_LOCK("DB Pessimistic Lock (SELECT FOR UPDATE)"),

    /**
     * JPA @Version-based optimistic locking with automatic retry
     * Handles conflicts via exponential backoff retry policy
     */
    DB_OPTIMISTIC_LOCK("DB Optimistic Lock (@Version with Retry)");

    private final String displayName;

    StrategyType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
