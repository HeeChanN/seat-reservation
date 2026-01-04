package com.example.seat_reservation.dto;

import com.example.seat_reservation.domain.enums.SeatStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SeatResponse {
    private Long id;
    private Long showId;
    private Integer rowNo;
    private Integer colNo;
    private String section;
    private SeatStatus status;
    private String holdId;
    private LocalDateTime holdExpiresAt;
}
