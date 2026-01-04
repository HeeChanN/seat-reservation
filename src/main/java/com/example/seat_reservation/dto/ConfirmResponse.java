package com.example.seat_reservation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfirmResponse {
    private Long seatId;
    private String holdId;
    private String status;
    private String message;
}
