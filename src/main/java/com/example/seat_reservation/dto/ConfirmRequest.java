package com.example.seat_reservation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfirmRequest {

    @NotNull(message = "Seat ID is required")
    private Long seatId;

    @NotBlank(message = "Hold ID is required")
    private String holdId;
}
