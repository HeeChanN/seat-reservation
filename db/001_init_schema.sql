-- Initial Schema for Seat Reservation System
-- MySQL 8.0+
-- Run: mysql -u testuser -p seat_reservation < db/001_init_schema.sql

-- ============================================================
-- Table: show
-- Description: Represents a performance/event with seats
-- ============================================================
CREATE TABLE IF NOT EXISTS `show` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `name` VARCHAR(255) NOT NULL COMMENT 'Show/performance name',
    `venue` VARCHAR(255) NOT NULL COMMENT 'Venue name',
    `show_date` DATETIME NOT NULL COMMENT 'Show date and time',
    `total_seats` INT NOT NULL DEFAULT 0 COMMENT 'Total number of seats',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX `idx_show_date` (`show_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- Table: seat
-- Description: Individual seats with status tracking
-- State machine: AVAILABLE -> HELD -> CONFIRMED (or BLOCKED)
-- ============================================================
CREATE TABLE IF NOT EXISTS `seat` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `show_id` BIGINT NOT NULL COMMENT 'Reference to show',
    `row_no` INT NOT NULL COMMENT 'Row number (1-indexed)',
    `col_no` INT NOT NULL COMMENT 'Column/seat number (1-indexed)',
    `section` VARCHAR(50) NULL COMMENT 'Section (A, B, C, etc.)',
    `status` VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' COMMENT 'AVAILABLE, HELD, CONFIRMED, BLOCKED',
    `hold_id` VARCHAR(100) NULL COMMENT 'Current hold ID (UUID)',
    `hold_expires_at` DATETIME NULL COMMENT 'Hold expiration timestamp',
    `version` INT NOT NULL DEFAULT 0 COMMENT 'Optimistic lock version',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    -- Foreign key
    CONSTRAINT `fk_seat_show` FOREIGN KEY (`show_id`) REFERENCES `show`(`id`) ON DELETE CASCADE,

    -- Indexes for performance
    INDEX `idx_seat_show_status` (`show_id`, `status`),
    INDEX `idx_seat_hold_expires` (`hold_expires_at`),

    -- Unique constraint: one seat per (show, row, col)
    UNIQUE KEY `uk_seat_location` (`show_id`, `row_no`, `col_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- Table: idempotency
-- Description: Tracks idempotency keys to prevent duplicate operations
-- ============================================================
CREATE TABLE IF NOT EXISTS `idempotency` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `scope` VARCHAR(50) NOT NULL COMMENT 'Operation scope (HOLD, CONFIRM, etc.)',
    `idem_key` VARCHAR(255) NOT NULL COMMENT 'Idempotency key from client',
    `response_status` INT NULL COMMENT 'HTTP status code',
    `response_body` TEXT NULL COMMENT 'Cached response body (JSON)',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `expires_at` DATETIME NOT NULL COMMENT 'Expiration time for cleanup',

    -- Unique constraint: one record per (scope, key)
    UNIQUE KEY `uk_idempotency_scope_key` (`scope`, `idem_key`),

    -- Index for cleanup job
    INDEX `idx_idempotency_expires` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- Verification queries
-- ============================================================
SHOW TABLES;
DESCRIBE `show`;
DESCRIBE `seat`;
DESCRIBE `idempotency`;
