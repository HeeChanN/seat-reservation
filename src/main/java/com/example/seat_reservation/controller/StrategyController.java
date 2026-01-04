package com.example.seat_reservation.controller;

import com.example.seat_reservation.dto.ApiResponse;
import com.example.seat_reservation.dto.StrategyInfoResponse;
import com.example.seat_reservation.dto.SwitchStrategyRequest;
import com.example.seat_reservation.service.strategy.SeatReservationStrategy;
import com.example.seat_reservation.service.strategy.StrategyRegistry;
import com.example.seat_reservation.service.strategy.StrategyType;
import io.swagger.v3.oas.annotations.Operation;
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
@RequestMapping("/api/v1/strategy")
@RequiredArgsConstructor
@Tag(name = "Strategy Management", description = "Manage concurrency control strategies")
public class StrategyController {

    private final StrategyRegistry strategyRegistry;

    @GetMapping
    @Operation(summary = "Get current strategy and available options")
    public ResponseEntity<ApiResponse<StrategyInfoResponse>> getCurrentStrategy() {
        StrategyType currentType = strategyRegistry.getCurrentStrategyType();
        SeatReservationStrategy currentStrategy = strategyRegistry.getCurrentStrategy();

        List<StrategyInfoResponse.StrategyOption> options = strategyRegistry.getAllStrategies()
                .entrySet()
                .stream()
                .map(entry -> StrategyInfoResponse.StrategyOption.builder()
                        .name(entry.getKey().name())
                        .displayName(entry.getKey().getDisplayName())
                        .description(entry.getValue().getDescription())
                        .build())
                .collect(Collectors.toList());

        StrategyInfoResponse response = StrategyInfoResponse.builder()
                .currentStrategy(currentType.name())
                .currentStrategyDescription(currentStrategy.getDescription())
                .availableStrategies(options)
                .build();

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping
    @Operation(summary = "Switch to a different concurrency control strategy")
    public ResponseEntity<ApiResponse<String>> switchStrategy(
            @Valid @RequestBody SwitchStrategyRequest request) {

        String strategyName = request.getStrategyName();

        StrategyType newStrategyType;
        try {
            newStrategyType = StrategyType.valueOf(strategyName.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid strategy name: {}", strategyName);
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Invalid strategy name: " + strategyName));
        }

        StrategyType oldStrategyType = strategyRegistry.getCurrentStrategyType();
        strategyRegistry.switchStrategy(newStrategyType);

        String message = String.format("Strategy switched from %s to %s",
                                        oldStrategyType.name(),
                                        newStrategyType.name());

        log.info(message);

        return ResponseEntity.ok(ApiResponse.success(message));
    }
}
