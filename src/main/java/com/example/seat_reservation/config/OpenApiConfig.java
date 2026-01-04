package com.example.seat_reservation.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Seat Reservation Concurrency Lab API")
                        .version("1.0.0")
                        .description("""
                            **Experimental platform for comparing concurrency control strategies**

                            This API demonstrates different approaches to handling high-contention seat reservations:

                            **Available Strategies:**
                            - `NAIVE_DB`: No concurrency control (demonstrates race conditions)
                            - `JVM_REENTRANT_LOCK_DB`: Per-seat locks (single instance only)
                            - `DB_CONDITIONAL_UPDATE`: Atomic compare-and-set (recommended)
                            - `DB_PESSIMISTIC_LOCK`: SELECT FOR UPDATE (strong consistency)

                            **Key Features:**
                            - Runtime strategy switching via `/api/v1/strategy`
                            - Idempotency support via `Idempotency-Key` header
                            - TTL-based seat holds with auto-expiration
                            - State machine: AVAILABLE → HELD → CONFIRMED

                            **Typical Flow:**
                            1. Initialize seats: `POST /api/v1/seats/init`
                            2. View available seats: `GET /api/v1/seats?showId=1`
                            3. Hold a seat: `POST /api/v1/reservations/hold` (requires Idempotency-Key)
                            4. Confirm hold: `POST /api/v1/reservations/confirm`
                            5. Or cancel hold: `DELETE /api/v1/reservations/hold/{seatId}`

                            **Error Codes:**
                            - `400`: Invalid request or missing Idempotency-Key
                            - `404`: Seat/hold not found
                            - `409`: Conflict (seat already held/confirmed, lock timeout)
                            - `410`: Hold expired
                            - `500`: Internal server error
                            """)
                        .contact(new Contact()
                                .name("Seat Reservation Lab")
                                .url("https://github.com/example/seat-reservation")))
                .servers(List.of(
                        new Server()
                                .url("http://localhost:8080")
                                .description("Local development server")
                ));
    }
}
