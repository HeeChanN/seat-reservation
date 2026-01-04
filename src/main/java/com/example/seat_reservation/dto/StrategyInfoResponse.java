package com.example.seat_reservation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StrategyInfoResponse {
    private String currentStrategy;
    private String currentStrategyDescription;
    private List<StrategyOption> availableStrategies;

    @Getter
    @AllArgsConstructor
    @Builder
    public static class StrategyOption {
        private String name;
        private String displayName;
        private String description;
    }
}
