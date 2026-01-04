package com.example.seat_reservation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InitSeatsResponse {
    private Long showId;
    private Integer totalSeats;
    private String message;
}
