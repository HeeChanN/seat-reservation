package com.example.seat_reservation.domain.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "idempotency",
    indexes = {
        @Index(name = "idx_idempotency_expires", columnList = "expires_at")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_idempotency_scope_key", columnNames = {"scope", "idem_key"})
    }
)
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Idempotency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String scope;

    @Column(name = "idem_key", nullable = false)
    private String idemKey;

    @Column(name = "response_status")
    private Integer responseStatus;

    @Column(name = "response_body", columnDefinition = "TEXT")
    private String responseBody;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
