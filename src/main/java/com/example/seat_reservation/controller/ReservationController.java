package com.example.seat_reservation.controller;

import com.example.seat_reservation.dto.*;
import com.example.seat_reservation.exception.InvalidRequestException;
import com.example.seat_reservation.service.ConfirmService;
import com.example.seat_reservation.service.HoldService;
import com.example.seat_reservation.service.IdempotencyService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@Slf4j
@RestController
@RequestMapping("/api/v1/reservations")
@RequiredArgsConstructor
@Tag(name = "Reservation", description = "Hold, confirm, and cancel seat reservations")
public class ReservationController {

    private final HoldService holdService;
    private final ConfirmService confirmService;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    private static final String HOLD_SCOPE = "HOLD";

    @PostMapping("/hold")
    @Operation(
        summary = "Hold a seat temporarily",
        description = "Attempts to hold a seat using the currently active concurrency control strategy. " +
                      "Requires an Idempotency-Key header to prevent duplicate holds. " +
                      "The hold will expire after the specified TTL (default 300 seconds)."
    )
    @ApiResponses(value = {
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "Seat successfully held",
            content = @Content(schema = @Schema(implementation = HoldResponse.class))
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "Missing Idempotency-Key header or invalid request"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "Seat not found"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "409",
            description = "Seat already held/confirmed or lock timeout"
        )
    })
    public ResponseEntity<ApiResponse<HoldResponse>> holdSeat(
            @Parameter(description = "Idempotency key to prevent duplicate requests", required = true)
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @Valid @RequestBody HoldRequest request) {

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw InvalidRequestException.missingIdempotencyKey();
        }

        log.info("Hold request: seatId={}, idempotencyKey={}", request.getSeatId(), idempotencyKey);

        // Check for existing idempotent response
        Optional<com.example.seat_reservation.domain.entity.Idempotency> existing =
                idempotencyService.findExisting(HOLD_SCOPE, idempotencyKey);

        if (existing.isPresent()) {
            log.info("Returning cached idempotent response for key: {}", idempotencyKey);
            com.example.seat_reservation.domain.entity.Idempotency record = existing.get();

            try {
                HoldResponse cachedResponse = objectMapper.readValue(
                    record.getResponseBody(),
                    HoldResponse.class
                );
                return ResponseEntity
                        .status(record.getResponseStatus())
                        .body(ApiResponse.success(cachedResponse, "Idempotent response"));
            } catch (JsonProcessingException e) {
                log.error("Failed to deserialize cached response", e);
                // Fall through to process request normally
            }
        }

        // Process hold request
        HoldResponse response = holdService.holdSeat(request);

        // Save idempotency record for future duplicate requests
        try {
            String responseBody = objectMapper.writeValueAsString(response);
            idempotencyService.save(HOLD_SCOPE, idempotencyKey, HttpStatus.OK.value(), responseBody);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize response for idempotency", e);
            // Don't fail the request, just log
        }

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/confirm")
    @Operation(
        summary = "Confirm a held seat",
        description = "Finalizes a reservation by confirming a previously held seat. " +
                      "Validates that the hold exists, matches the provided holdId, and has not expired."
    )
    @ApiResponses(value = {
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "Seat successfully confirmed"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "Seat not found"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "409",
            description = "Hold ID mismatch or seat already confirmed"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "410",
            description = "Hold has expired"
        )
    })
    public ResponseEntity<ApiResponse<ConfirmResponse>> confirmSeat(
            @Valid @RequestBody ConfirmRequest request) {

        log.info("Confirm request: seatId={}, holdId={}", request.getSeatId(), request.getHoldId());

        ConfirmResponse response = confirmService.confirmHold(request);

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/hold/{seatId}")
    @Operation(
        summary = "Cancel a seat hold",
        description = "Releases a held seat back to AVAILABLE status. " +
                      "Validates that the hold exists and the holdId matches."
    )
    @ApiResponses(value = {
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "Hold successfully cancelled"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "Seat not found"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "409",
            description = "Seat not held or hold ID mismatch"
        )
    })
    public ResponseEntity<ApiResponse<String>> cancelHold(
            @Parameter(description = "Seat ID", required = true)
            @PathVariable Long seatId,
            @Parameter(description = "Hold ID to cancel", required = true)
            @RequestParam String holdId) {

        log.info("Cancel hold request: seatId={}, holdId={}", seatId, holdId);

        holdService.cancelHold(seatId, holdId);

        return ResponseEntity.ok(ApiResponse.success("Hold cancelled successfully"));
    }
}
