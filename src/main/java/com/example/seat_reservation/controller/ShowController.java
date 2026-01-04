package com.example.seat_reservation.controller;

import com.example.seat_reservation.domain.entity.Show;
import com.example.seat_reservation.dto.ApiResponse;
import com.example.seat_reservation.dto.ShowRequest;
import com.example.seat_reservation.dto.ShowResponse;
import com.example.seat_reservation.exception.SeatNotFoundException;
import com.example.seat_reservation.repository.ShowRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/v1/shows")
@RequiredArgsConstructor
@Tag(name = "Show Management", description = "Manage shows/performances")
public class ShowController {

    private final ShowRepository showRepository;

    @PostMapping
    @Operation(summary = "Create a new show")
    public ResponseEntity<ApiResponse<ShowResponse>> createShow(
            @Valid @RequestBody ShowRequest request) {

        Show show = Show.builder()
                .name(request.getName())
                .venue(request.getVenue())
                .showDate(request.getShowDate())
                .totalSeats(0)
                .build();

        show = showRepository.save(show);

        ShowResponse response = toResponse(show);

        log.info("Created show: id={}, name={}", show.getId(), show.getName());

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get show by ID")
    public ResponseEntity<ApiResponse<ShowResponse>> getShow(@PathVariable Long id) {
        Show show = showRepository.findById(id)
                .orElseThrow(() -> new SeatNotFoundException("Show not found: " + id));

        return ResponseEntity.ok(ApiResponse.success(toResponse(show)));
    }

    @GetMapping
    @Operation(summary = "List all shows")
    public ResponseEntity<ApiResponse<List<ShowResponse>>> listShows() {
        List<Show> shows = showRepository.findAll();

        List<ShowResponse> response = shows.stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/upcoming")
    @Operation(summary = "List upcoming shows")
    public ResponseEntity<ApiResponse<List<ShowResponse>>> listUpcomingShows() {
        List<Show> shows = showRepository.findByShowDateAfterOrderByShowDateAsc(LocalDateTime.now());

        List<ShowResponse> response = shows.stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    private ShowResponse toResponse(Show show) {
        return ShowResponse.builder()
                .id(show.getId())
                .name(show.getName())
                .venue(show.getVenue())
                .showDate(show.getShowDate())
                .totalSeats(show.getTotalSeats())
                .build();
    }
}
