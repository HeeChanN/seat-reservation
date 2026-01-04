package com.example.seat_reservation.repository;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    // ============================================================
    // Basic queries
    // ============================================================

    List<Seat> findByShowIdOrderByRowNoAscColNoAsc(Long showId);

    List<Seat> findByShowIdAndStatus(Long showId, SeatStatus status);

    @Query("SELECT COUNT(s) FROM Seat s WHERE s.showId = :showId AND s.status = :status")
    long countByShowIdAndStatus(@Param("showId") Long showId, @Param("status") SeatStatus status);

    // ============================================================
    // Strategy 1: NAIVE_DB - No WHERE condition (demonstrates race condition)
    // Returns: number of rows affected (should always be 1, but can be unreliable)
    // ============================================================

    @Modifying
    @Query("UPDATE Seat s SET s.status = :status, s.holdId = :holdId, s.holdExpiresAt = :expiresAt " +
           "WHERE s.id = :seatId")
    int naiveHoldUpdate(
        @Param("seatId") Long seatId,
        @Param("status") SeatStatus status,
        @Param("holdId") String holdId,
        @Param("expiresAt") LocalDateTime expiresAt
    );

    // ============================================================
    // Strategy 2: DB_CONDITIONAL_UPDATE - Atomic compare-and-set
    // Updates only if status is AVAILABLE (WHERE condition ensures atomicity)
    // Returns: 1 if successful (seat was AVAILABLE), 0 if failed (already held/confirmed)
    // ============================================================

    @Modifying
    @Query("UPDATE Seat s SET s.status = :newStatus, s.holdId = :holdId, s.holdExpiresAt = :expiresAt " +
           "WHERE s.id = :seatId AND s.status = 'AVAILABLE'")
    int conditionalHoldUpdate(
        @Param("seatId") Long seatId,
        @Param("newStatus") SeatStatus newStatus,
        @Param("holdId") String holdId,
        @Param("expiresAt") LocalDateTime expiresAt
    );

    // ============================================================
    // CONFIRM operation - Validates hold ownership and expiration
    // Returns: 1 if successful, 0 if hold expired or holdId mismatch
    // ============================================================

    @Modifying
    @Query("UPDATE Seat s SET s.status = 'CONFIRMED', s.holdExpiresAt = NULL " +
           "WHERE s.id = :seatId " +
           "AND s.status = 'HELD' " +
           "AND s.holdId = :holdId " +
           "AND s.holdExpiresAt > :now")
    int confirmUpdate(
        @Param("seatId") Long seatId,
        @Param("holdId") String holdId,
        @Param("now") LocalDateTime now
    );

    // ============================================================
    // CANCEL operation - Releases hold if holdId matches
    // Returns: 1 if successful, 0 if holdId mismatch or already released
    // ============================================================

    @Modifying
    @Query("UPDATE Seat s SET s.status = 'AVAILABLE', s.holdId = NULL, s.holdExpiresAt = NULL " +
           "WHERE s.id = :seatId " +
           "AND s.status = 'HELD' " +
           "AND s.holdId = :holdId")
    int cancelUpdate(
        @Param("seatId") Long seatId,
        @Param("holdId") String holdId
    );

    // ============================================================
    // TTL Expiration Scanner - Returns expired holds to AVAILABLE
    // ============================================================
    @Modifying
    @Query("UPDATE Seat s SET s.status = 'AVAILABLE', s.holdId = NULL, s.holdExpiresAt = NULL " +
           "WHERE s.status = 'HELD' " +
           "AND s.holdExpiresAt < :now")
    int releaseExpiredHolds(@Param("now") LocalDateTime now);

    @Query("SELECT s FROM Seat s WHERE s.status = 'HELD' AND s.holdExpiresAt < :now")
    List<Seat> findExpiredHolds(@Param("now") LocalDateTime now);

    // ============================================================
    // Strategy 3: DB_PESSIMISTIC_LOCK - SELECT ... FOR UPDATE
    // Acquires exclusive row lock until transaction commits
    // Returns: Optional<Seat> with lock held (other transactions will wait)
    // ============================================================

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Seat s WHERE s.id = :seatId")
    Optional<Seat> findByIdForUpdate(@Param("seatId") Long seatId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Seat s WHERE s.id = :seatId AND s.status = 'AVAILABLE'")
    Optional<Seat> findAvailableSeatByIdForUpdate(@Param("seatId") Long seatId);
}
