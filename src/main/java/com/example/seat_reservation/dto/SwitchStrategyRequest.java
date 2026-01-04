package com.example.seat_reservation.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class SwitchStrategyRequest {

    @NotBlank(message = "Strategy name is required")
    private String strategyName;
}
