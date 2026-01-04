package com.example.seat_reservation.repository;

import com.example.seat_reservation.domain.entity.Idempotency;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface IdempotencyRepository extends JpaRepository<Idempotency, Long> {

    /**
     * Find idempotency record by scope and key
     * Used to check if request was already processed
     */
    Optional<Idempotency> findByScopeAndIdemKey(String scope, String idemKey);

    /**
     * Check if idempotency key exists (faster than fetching full entity)
     */
    boolean existsByScopeAndIdemKey(String scope, String idemKey);

    /**
     * Cleanup expired idempotency records (background job)
     * Returns: number of deleted records
     */
    @Modifying
    @Query("DELETE FROM Idempotency i WHERE i.expiresAt < :now")
    int deleteExpired(@Param("now") LocalDateTime now);

    /**
     * Find expired records for logging/debugging
     */
    @Query("SELECT i FROM Idempotency i WHERE i.expiresAt < :now")
    java.util.List<Idempotency> findExpired(@Param("now") LocalDateTime now);
}
