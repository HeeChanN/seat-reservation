package com.example.seat_reservation.controller;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.dto.*;
import com.example.seat_reservation.service.SeatInitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/v1/seats")
@RequiredArgsConstructor
@Tag(name = "Seat Management", description = "Initialize and view seats")
public class SeatController {

    private final SeatInitService seatInitService;

    @PostMapping("/init")
    @Operation(
        summary = "Initialize seats for a show",
        description = "Creates a grid of seats with the specified rows and columns. " +
                      "Any existing seats for this show will be deleted first."
    )
    public ResponseEntity<ApiResponse<InitSeatsResponse>> initializeSeats(
            @Valid @RequestBody InitSeatsRequest request) {

        log.info("Initializing seats: showId={}, rows={}, cols={}, section={}",
                 request.getShowId(), request.getRows(), request.getCols(), request.getSection());

        int totalSeats = seatInitService.initializeSeats(
            request.getShowId(),
            request.getRows(),
            request.getCols(),
            request.getSection()
        );

        InitSeatsResponse response = InitSeatsResponse.builder()
                .showId(request.getShowId())
                .totalSeats(totalSeats)
                .message(String.format("Successfully initialized %d seats", totalSeats))
                .build();

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    @Operation(
        summary = "List all seats for a show",
        description = "Returns all seats with their current status (AVAILABLE/HELD/CONFIRMED/BLOCKED)"
    )
    public ResponseEntity<ApiResponse<List<SeatResponse>>> listSeats(
            @Parameter(description = "Show ID", required = true)
            @RequestParam Long showId) {

        log.debug("Listing seats for showId={}", showId);

        List<Seat> seats = seatInitService.getSeats(showId);

        List<SeatResponse> response = seats.stream()
                .map(seat -> SeatResponse.builder()
                        .id(seat.getId())
                        .showId(seat.getShowId())
                        .rowNo(seat.getRowNo())
                        .colNo(seat.getColNo())
                        .section(seat.getSection())
                        .status(seat.getStatus())
                        .holdId(seat.getHoldId())
                        .holdExpiresAt(seat.getHoldExpiresAt())
                        .build())
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/stats")
    @Operation(
        summary = "Get seat statistics by status",
        description = "Returns count of seats in each status (AVAILABLE/HELD/CONFIRMED/BLOCKED)"
    )
    public ResponseEntity<ApiResponse<SeatStatsResponse>> getStats(
            @Parameter(description = "Show ID", required = true)
            @RequestParam Long showId) {

        long available = seatInitService.countByStatus(showId, SeatStatus.AVAILABLE);
        long held = seatInitService.countByStatus(showId, SeatStatus.HELD);
        long confirmed = seatInitService.countByStatus(showId, SeatStatus.CONFIRMED);
        long blocked = seatInitService.countByStatus(showId, SeatStatus.BLOCKED);

        SeatStatsResponse response = SeatStatsResponse.builder()
                .showId(showId)
                .available(available)
                .held(held)
                .confirmed(confirmed)
                .blocked(blocked)
                .total(available + held + confirmed + blocked)
                .build();

        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
