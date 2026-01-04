package com.example.seat_reservation.service.strategy;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.dto.HoldRequest;
import com.example.seat_reservation.dto.HoldResponse;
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
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DbOptimisticLockStrategy 단위 테스트")
class DbOptimisticLockStrategyTest {

    @Mock
    private SeatRepository seatRepository;

    @InjectMocks
    private DbOptimisticLockStrategy strategy;

    private Long seatId;
    private Seat availableSeat;

    @BeforeEach
    void setUp() {
        seatId = 1L;
        availableSeat = Seat.builder()
                .id(seatId)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.AVAILABLE)
                .version(0)
                .build();
    }

    @Test
    @DisplayName("정상적인 hold: AVAILABLE 상태의 좌석을 HELD로 변경")
    void holdSeat_Success() {
        // Given
        when(seatRepository.findById(seatId))
                .thenReturn(Optional.of(availableSeat));
        when(seatRepository.save(any(Seat.class)))
                .thenReturn(availableSeat);

        HoldRequest request = HoldRequest.builder()
                .seatId(seatId)
                .ttlSeconds(300)
                .build();

        // When
        HoldResponse response = strategy.holdSeat(request);

        // Then
        assertThat(response).isNotNull();
        assertThat(response.getSeatId()).isEqualTo(seatId);
        assertThat(response.getHoldId()).isNotNull();
        assertThat(response.getExpiresAt()).isAfter(LocalDateTime.now());
        assertThat(response.getMessage()).contains("Optimistic Lock");

        verify(seatRepository).findById(seatId);
        verify(seatRepository).save(any(Seat.class));
    }

    @Test
    @DisplayName("좌석 없음: SeatNotFoundException 발생")
    void holdSeat_SeatNotFound_ThrowsException() {
        // Given
        when(seatRepository.findById(seatId))
                .thenReturn(Optional.empty());

        HoldRequest request = HoldRequest.builder()
                .seatId(seatId)
                .ttlSeconds(300)
                .build();

        // When & Then
        assertThatThrownBy(() -> strategy.holdSeat(request))
                .isInstanceOf(SeatNotFoundException.class);

        verify(seatRepository).findById(seatId);
        verify(seatRepository, never()).save(any(Seat.class));
    }

    @Test
    @DisplayName("이미 점유된 좌석: SeatConflictException 발생")
    void holdSeat_AlreadyHeld_ThrowsException() {
        // Given
        Seat heldSeat = Seat.builder()
                .id(seatId)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.HELD)
                .holdId("existing-hold-id")
                .holdExpiresAt(LocalDateTime.now().plusMinutes(5))
                .version(1)
                .build();

        when(seatRepository.findById(seatId))
                .thenReturn(Optional.of(heldSeat));

        HoldRequest request = HoldRequest.builder()
                .seatId(seatId)
                .ttlSeconds(300)
                .build();

        // When & Then
        assertThatThrownBy(() -> strategy.holdSeat(request))
                .isInstanceOf(SeatConflictException.class)
                .hasMessageContaining("not available");

        verify(seatRepository).findById(seatId);
        verify(seatRepository, never()).save(any(Seat.class));
    }

    @Test
    @DisplayName("낙관적 락 충돌 후 재시도 성공")
    void holdSeat_OptimisticLockConflict_RetrySuccess() {
        // Given
        // 재시도 시마다 새로운 AVAILABLE 상태의 seat 인스턴스 반환
        Seat freshSeat1 = Seat.builder()
                .id(seatId)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.AVAILABLE)
                .version(0)
                .build();

        Seat freshSeat2 = Seat.builder()
                .id(seatId)
                .showId(1L)
                .rowNo(1)
                .colNo(1)
                .status(SeatStatus.AVAILABLE)
                .version(0)
                .build();

        when(seatRepository.findById(seatId))
                .thenReturn(Optional.of(freshSeat1))
                .thenReturn(Optional.of(freshSeat2));

        when(seatRepository.save(any(Seat.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException("Version mismatch", null))
                .thenReturn(availableSeat);

        HoldRequest request = HoldRequest.builder()
                .seatId(seatId)
                .ttlSeconds(300)
                .build();

        // When
        HoldResponse response = strategy.holdSeat(request);

        // Then
        assertThat(response).isNotNull();
        assertThat(response.getSeatId()).isEqualTo(seatId);

        // 첫 시도 실패 후 재시도로 2번 호출됨
        verify(seatRepository, times(2)).findById(seatId);
        verify(seatRepository, times(2)).save(any(Seat.class));
    }

    @Test
    @DisplayName("낙관적 락 충돌 지속: 재시도 소진 후 SeatConflictException 발생")
    void holdSeat_OptimisticLockConflictPersists_ThrowsException() {
        // Given
        // maxAttempts=5이므로 5번 시도를 위해 5개의 fresh seat 필요
        when(seatRepository.findById(seatId))
                .thenAnswer(invocation -> Optional.of(Seat.builder()
                        .id(seatId)
                        .showId(1L)
                        .rowNo(1)
                        .colNo(1)
                        .status(SeatStatus.AVAILABLE)
                        .version(0)
                        .build()));

        when(seatRepository.save(any(Seat.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException("Version mismatch", null));

        HoldRequest request = HoldRequest.builder()
                .seatId(seatId)
                .ttlSeconds(300)
                .build();

        // When & Then
        assertThatThrownBy(() -> strategy.holdSeat(request))
                .isInstanceOf(SeatConflictException.class)
                .hasMessageContaining("high contention");

        // maxAttempts=5이므로 5번 시도
        verify(seatRepository, times(5)).findById(seatId);
        verify(seatRepository, times(5)).save(any(Seat.class));
    }

    @Test
    @DisplayName("Strategy 메타데이터 확인")
    void getStrategyMetadata() {
        // When & Then
        assertThat(strategy.getStrategyName()).isEqualTo("DB_OPTIMISTIC_LOCK");
        assertThat(strategy.getDescription()).contains("@Version");
        assertThat(strategy.getDescription()).contains("retry");
    }
}
