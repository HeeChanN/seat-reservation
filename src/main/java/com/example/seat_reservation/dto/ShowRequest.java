package com.example.seat_reservation.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShowRequest {

    @NotBlank(message = "Show name is required")
    private String name;

    @NotBlank(message = "Venue is required")
    private String venue;

    @NotNull(message = "Show date is required")
    @Future(message = "Show date must be in the future")
    private LocalDateTime showDate;
}
