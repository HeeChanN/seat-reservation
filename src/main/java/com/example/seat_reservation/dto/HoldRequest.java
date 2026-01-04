package com.example.seat_reservation.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HoldRequest {

    @NotNull(message = "Seat ID is required")
    private Long seatId;

    @Positive(message = "TTL must be positive")
    private Integer ttlSeconds;
}
