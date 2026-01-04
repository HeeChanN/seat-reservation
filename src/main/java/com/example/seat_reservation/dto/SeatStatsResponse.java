package com.example.seat_reservation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SeatStatsResponse {
    private Long showId;
    private Long available;
    private Long held;
    private Long confirmed;
    private Long blocked;
    private Long total;
}
