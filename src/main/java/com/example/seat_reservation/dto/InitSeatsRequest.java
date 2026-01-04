package com.example.seat_reservation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InitSeatsRequest {

    @NotNull(message = "Show ID is required")
    private Long showId;

    @NotNull(message = "Number of rows is required")
    @Min(value = 1, message = "Rows must be at least 1")
    @Max(value = 100, message = "Rows cannot exceed 100")
    private Integer rows;

    @NotNull(message = "Number of columns is required")
    @Min(value = 1, message = "Columns must be at least 1")
    @Max(value = 100, message = "Columns cannot exceed 100")
    private Integer cols;

    private String section;
}
