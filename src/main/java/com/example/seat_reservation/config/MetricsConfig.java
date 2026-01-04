package com.example.seat_reservation.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Micrometer metrics configuration
 */
@Configuration
public class MetricsConfig {

    /**
     * Common tags to be added to all metrics
     */
    @Bean
    public io.micrometer.core.instrument.config.MeterFilter commonTags() {
        return io.micrometer.core.instrument.config.MeterFilter.commonTags(
            Tags.of(
                Tag.of("application", "seat-reservation"),
                Tag.of("environment", "development")
            )
        );
    }
}
