package com.example.seat_reservation.domain.entity;

import com.example.seat_reservation.domain.enums.SeatStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "seat",
    indexes = {
        @Index(name = "idx_seat_show_status", columnList = "show_id, status"),
        @Index(name = "idx_seat_hold_expires", columnList = "hold_expires_at")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_seat_location", columnNames = {"show_id", "row_no", "col_no"})
    }
)
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "show_id", nullable = false)
    private Long showId;

    @Column(name = "row_no", nullable = false)
    private Integer rowNo;

    @Column(name = "col_no", nullable = false)
    private Integer colNo;

    @Column(length = 50)
    private String section;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SeatStatus status;

    @Column(name = "hold_id", length = 100)
    private String holdId;

    @Column(name = "hold_expires_at")
    private LocalDateTime holdExpiresAt;

    @Version
    @Column(nullable = false)
    private Integer version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (status == null) {
            status = SeatStatus.AVAILABLE;
        }
        if (version == null) {
            version = 0;
        }
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    // Business methods for state transitions
    public void hold(String holdId, LocalDateTime expiresAt) {
        this.status = SeatStatus.HELD;
        this.holdId = holdId;
        this.holdExpiresAt = expiresAt;
    }

    public void confirm() {
        this.status = SeatStatus.CONFIRMED;
        this.holdExpiresAt = null;
    }

    public void release() {
        this.status = SeatStatus.AVAILABLE;
        this.holdId = null;
        this.holdExpiresAt = null;
    }

    public void block() {
        this.status = SeatStatus.BLOCKED;
        this.holdId = null;
        this.holdExpiresAt = null;
    }

    public boolean isAvailable() {
        return status == SeatStatus.AVAILABLE;
    }

    public boolean isHeld() {
        return status == SeatStatus.HELD;
    }

    public boolean isConfirmed() {
        return status == SeatStatus.CONFIRMED;
    }

    public boolean isExpired() {
        return isHeld() && holdExpiresAt != null && holdExpiresAt.isBefore(LocalDateTime.now());
    }
}
