-- Database and User Setup for Seat Reservation System
-- Run this as MySQL root user:
-- mysql -u root -p < db/000_setup.sql

-- Create database
CREATE DATABASE IF NOT EXISTS seat_reservation CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- Create user (if not exists)
CREATE USER IF NOT EXISTS 'testuser'@'localhost' IDENTIFIED BY 'test13579';

-- Grant all privileges on seat_reservation database to testuser
GRANT ALL PRIVILEGES ON seat_reservation.* TO 'testuser'@'localhost';

-- Apply changes
FLUSH PRIVILEGES;

-- Verify
SELECT User, Host FROM mysql.user WHERE User = 'testuser';
SHOW DATABASES LIKE 'seat_reservation';
