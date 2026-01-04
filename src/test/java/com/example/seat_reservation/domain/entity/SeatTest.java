package com.example.seat_reservation.domain.entity;

import com.example.seat_reservation.domain.enums.SeatStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;

@DisplayName("Seat 엔티티 상태 전이 테스트")
class SeatTest {

    private Seat seat;

    @BeforeEach
    void setUp() {
        seat = Seat.builder()
                .id(1L)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.AVAILABLE)
                .build();
    }

    @Test
    @DisplayName("AVAILABLE → HELD: hold() 메서드로 상태 전이")
    void stateTransition_AvailableToHeld() {
        // Given
        String holdId = "test-hold-123";
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(5);

        // When
        seat.hold(holdId, expiresAt);

        // Then
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.HELD);
        assertThat(seat.getHoldId()).isEqualTo(holdId);
        assertThat(seat.getHoldExpiresAt()).isEqualTo(expiresAt);
    }

    @Test
    @DisplayName("HELD → CONFIRMED: confirm() 메서드로 상태 전이")
    void stateTransition_HeldToConfirmed() {
        // Given
        seat.hold("test-hold", LocalDateTime.now().plusMinutes(5));

        // When
        seat.confirm();

        // Then
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.CONFIRMED);
        assertThat(seat.getHoldExpiresAt()).isNull();
    }

    @Test
    @DisplayName("HELD → AVAILABLE: release() 메서드로 취소/만료")
    void stateTransition_HeldToAvailable() {
        // Given
        seat.hold("test-hold", LocalDateTime.now().plusMinutes(5));

        // When
        seat.release();

        // Then
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        assertThat(seat.getHoldId()).isNull();
        assertThat(seat.getHoldExpiresAt()).isNull();
    }

    @Test
    @DisplayName("* → BLOCKED: block() 메서드로 관리자 블록")
    void stateTransition_AnyToBlocked() {
        // When
        seat.block();

        // Then
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.BLOCKED);
        assertThat(seat.getHoldId()).isNull();
        assertThat(seat.getHoldExpiresAt()).isNull();
    }

    @Test
    @DisplayName("isExpired(): 만료되지 않은 hold")
    void isExpired_NotExpired_ReturnsFalse() {
        // Given
        seat.hold("test-hold", LocalDateTime.now().plusMinutes(5));

        // When & Then
        assertThat(seat.isExpired()).isFalse();
    }

    @Test
    @DisplayName("isExpired(): 만료된 hold")
    void isExpired_Expired_ReturnsTrue() {
        // Given
        seat.hold("test-hold", LocalDateTime.now().minusMinutes(1));

        // When & Then
        assertThat(seat.isExpired()).isTrue();
    }

    @Test
    @DisplayName("isExpired(): AVAILABLE 상태는 만료되지 않음")
    void isExpired_Available_ReturnsFalse() {
        // When & Then
        assertThat(seat.isExpired()).isFalse();
    }

    @Test
    @DisplayName("상태 확인 메서드: isAvailable(), isHeld(), isConfirmed()")
    void statusCheckMethods() {
        // AVAILABLE
        assertThat(seat.isAvailable()).isTrue();
        assertThat(seat.isHeld()).isFalse();
        assertThat(seat.isConfirmed()).isFalse();

        // HELD
        seat.hold("test", LocalDateTime.now().plusMinutes(5));
        assertThat(seat.isAvailable()).isFalse();
        assertThat(seat.isHeld()).isTrue();
        assertThat(seat.isConfirmed()).isFalse();

        // CONFIRMED
        seat.confirm();
        assertThat(seat.isAvailable()).isFalse();
        assertThat(seat.isHeld()).isFalse();
        assertThat(seat.isConfirmed()).isTrue();
    }
}
