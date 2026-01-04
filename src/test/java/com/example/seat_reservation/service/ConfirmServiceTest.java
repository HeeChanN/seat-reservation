package com.example.seat_reservation.service;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.dto.ConfirmRequest;
import com.example.seat_reservation.dto.ConfirmResponse;
import com.example.seat_reservation.exception.HoldExpiredException;
import com.example.seat_reservation.exception.SeatConflictException;
import com.example.seat_reservation.exception.SeatNotFoundException;
import com.example.seat_reservation.repository.SeatRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ConfirmService 단위 테스트")
class ConfirmServiceTest {

    @Mock
    private SeatRepository seatRepository;

    @InjectMocks
    private ConfirmService confirmService;

    private Long seatId;
    private String holdId;
    private Seat seat;

    @BeforeEach
    void setUp() {
        seatId = 1L;
        holdId = "test-hold-id-123";
        seat = Seat.builder()
                .id(seatId)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.HELD)
                .holdId(holdId)
                .holdExpiresAt(LocalDateTime.now().plusMinutes(5))
                .build();
    }

    @Test
    @DisplayName("정상적인 확정: HELD 상태의 좌석을 CONFIRMED로 변경")
    void confirmSeat_Success() {
        // Given
        when(seatRepository.confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class)))
                .thenReturn(1);

        ConfirmRequest request = ConfirmRequest.builder()
                .seatId(seatId)
                .holdId(holdId)
                .build();

        // When
        ConfirmResponse response = confirmService.confirmHold(request);

        // Then
        assertThat(response).isNotNull();
        assertThat(response.getSeatId()).isEqualTo(seatId);
        assertThat(response.getHoldId()).isEqualTo(holdId);
        assertThat(response.getStatus()).isEqualTo("CONFIRMED");

        verify(seatRepository).confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("만료된 hold 확정 시도: HoldExpiredException 발생")
    void confirmSeat_ExpiredHold_ThrowsException() {
        // Given
        Seat expiredSeat = Seat.builder()
                .id(seatId)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.HELD)
                .holdId(holdId)
                .holdExpiresAt(LocalDateTime.now().minusMinutes(1)) // 만료됨
                .build();

        when(seatRepository.confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class)))
                .thenReturn(0); // 업데이트 실패
        when(seatRepository.findById(seatId))
                .thenReturn(Optional.of(expiredSeat));

        ConfirmRequest request = ConfirmRequest.builder()
                .seatId(seatId)
                .holdId(holdId)
                .build();

        // When & Then
        assertThatThrownBy(() -> confirmService.confirmHold(request))
                .isInstanceOf(HoldExpiredException.class)
                .hasMessageContaining(holdId);

        verify(seatRepository).confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class));
        verify(seatRepository).findById(seatId);
    }

    @Test
    @DisplayName("잘못된 holdId로 확정 시도: SeatConflictException 발생")
    void confirmSeat_InvalidHoldId_ThrowsException() {
        // Given
        String wrongHoldId = "wrong-hold-id";

        when(seatRepository.confirmUpdate(eq(seatId), eq(wrongHoldId), any(LocalDateTime.class)))
                .thenReturn(0);
        when(seatRepository.findById(seatId))
                .thenReturn(Optional.of(seat));

        ConfirmRequest request = ConfirmRequest.builder()
                .seatId(seatId)
                .holdId(wrongHoldId)
                .build();

        // When & Then
        assertThatThrownBy(() -> confirmService.confirmHold(request))
                .isInstanceOf(SeatConflictException.class)
                .hasMessageContaining("mismatch");

        verify(seatRepository).confirmUpdate(eq(seatId), eq(wrongHoldId), any(LocalDateTime.class));
        verify(seatRepository).findById(seatId);
    }

    @Test
    @DisplayName("이미 확정된 좌석 재확정 시도: SeatConflictException 발생")
    void confirmSeat_AlreadyConfirmed_ThrowsException() {
        // Given
        Seat confirmedSeat = Seat.builder()
                .id(seatId)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.CONFIRMED)
                .build();

        when(seatRepository.confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class)))
                .thenReturn(0);
        when(seatRepository.findById(seatId))
                .thenReturn(Optional.of(confirmedSeat));

        ConfirmRequest request = ConfirmRequest.builder()
                .seatId(seatId)
                .holdId(holdId)
                .build();

        // When & Then
        assertThatThrownBy(() -> confirmService.confirmHold(request))
                .isInstanceOf(SeatConflictException.class)
                .hasMessageContaining("confirmed");

        verify(seatRepository).confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class));
        verify(seatRepository).findById(seatId);
    }

    @Test
    @DisplayName("존재하지 않는 좌석 확정 시도: SeatNotFoundException 발생")
    void confirmSeat_SeatNotFound_ThrowsException() {
        // Given
        when(seatRepository.confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class)))
                .thenReturn(0);
        when(seatRepository.findById(seatId))
                .thenReturn(Optional.empty());

        ConfirmRequest request = ConfirmRequest.builder()
                .seatId(seatId)
                .holdId(holdId)
                .build();

        // When & Then
        assertThatThrownBy(() -> confirmService.confirmHold(request))
                .isInstanceOf(SeatNotFoundException.class);

        verify(seatRepository).confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class));
        verify(seatRepository).findById(seatId);
    }

    @Test
    @DisplayName("AVAILABLE 상태 좌석 확정 시도: SeatConflictException 발생")
    void confirmSeat_AvailableSeat_ThrowsException() {
        // Given
        Seat availableSeat = Seat.builder()
                .id(seatId)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.AVAILABLE)
                .build();

        when(seatRepository.confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class)))
                .thenReturn(0);
        when(seatRepository.findById(seatId))
                .thenReturn(Optional.of(availableSeat));

        ConfirmRequest request = ConfirmRequest.builder()
                .seatId(seatId)
                .holdId(holdId)
                .build();

        // When & Then
        assertThatThrownBy(() -> confirmService.confirmHold(request))
                .isInstanceOf(SeatConflictException.class);

        verify(seatRepository).confirmUpdate(eq(seatId), eq(holdId), any(LocalDateTime.class));
        verify(seatRepository).findById(seatId);
    }
}
