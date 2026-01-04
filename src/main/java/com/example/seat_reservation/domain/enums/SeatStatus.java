package com.example.seat_reservation.domain.enums;

public enum SeatStatus {
    AVAILABLE,  // Seat is available for reservation
    HELD,       // Seat is temporarily held (with TTL)
    CONFIRMED,  // Seat is confirmed/reserved
    BLOCKED     // Seat is blocked by admin
}
