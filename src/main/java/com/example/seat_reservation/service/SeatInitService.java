package com.example.seat_reservation.service;

import com.example.seat_reservation.domain.entity.Seat;
import com.example.seat_reservation.domain.entity.Show;
import com.example.seat_reservation.domain.enums.SeatStatus;
import com.example.seat_reservation.exception.SeatNotFoundException;
import com.example.seat_reservation.repository.SeatRepository;
import com.example.seat_reservation.repository.ShowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SeatInitService {

    private final ShowRepository showRepository;
    private final SeatRepository seatRepository;

    /**
     * Initialize seats for a show with the given row/column layout
     * @param showId The show to initialize seats for
     * @param rows Number of rows
     * @param cols Number of seats per row
     * @return Number of seats created
     */
    @Transactional
    public int initializeSeats(Long showId, int rows, int cols) {
        return initializeSeats(showId, rows, cols, null);
    }

    /**
     * Initialize seats with optional section name
     * @param showId The show to initialize seats for
     * @param rows Number of rows
     * @param cols Number of seats per row
     * @param section Optional section name (e.g., "A", "B", "VIP")
     * @return Number of seats created
     */
    @Transactional
    public int initializeSeats(Long showId, int rows, int cols, String section) {
        log.info("Initializing seats for show={}, rows={}, cols={}, section={}",
                 showId, rows, cols, section);

        Show show = showRepository.findById(showId)
                .orElseThrow(() -> SeatNotFoundException.of(showId));

        // Delete existing seats for this show (if any)
        List<Seat> existingSeats = seatRepository.findByShowIdOrderByRowNoAscColNoAsc(showId);
        if (!existingSeats.isEmpty()) {
            log.warn("Deleting {} existing seats for show={}", existingSeats.size(), showId);
            seatRepository.deleteAll(existingSeats);
        }

        // Create new seats
        List<Seat> seats = new ArrayList<>();
        for (int row = 1; row <= rows; row++) {
            for (int col = 1; col <= cols; col++) {
                Seat seat = Seat.builder()
                        .showId(showId)
                        .rowNo(row)
                        .colNo(col)
                        .section(section)
                        .status(SeatStatus.AVAILABLE)
                        .version(0)
                        .build();
                seats.add(seat);
            }
        }

        seatRepository.saveAll(seats);

        int totalSeats = rows * cols;
        log.info("Created {} seats for show={}", totalSeats, showId);

        return totalSeats;
    }

    /**
     * Initialize seats with multiple sections
     * @param showId The show to initialize seats for
     * @param sections List of section configurations (section name, rows, cols)
     * @return Total number of seats created
     */
    @Transactional
    public int initializeSeatsWithSections(Long showId, List<SectionConfig> sections) {
        log.info("Initializing seats for show={} with {} sections", showId, sections.size());

        Show show = showRepository.findById(showId)
                .orElseThrow(() -> SeatNotFoundException.of(showId));

        // Delete existing seats
        List<Seat> existingSeats = seatRepository.findByShowIdOrderByRowNoAscColNoAsc(showId);
        if (!existingSeats.isEmpty()) {
            seatRepository.deleteAll(existingSeats);
        }

        int totalSeats = 0;
        for (SectionConfig config : sections) {
            totalSeats += initializeSeats(showId, config.rows, config.cols, config.sectionName);
        }

        return totalSeats;
    }

    /**
     * Get all seats for a show
     */
    @Transactional(readOnly = true)
    public List<Seat> getSeats(Long showId) {
        return seatRepository.findByShowIdOrderByRowNoAscColNoAsc(showId);
    }

    /**
     * Get seat count by status
     */
    @Transactional(readOnly = true)
    public long countByStatus(Long showId, SeatStatus status) {
        return seatRepository.countByShowIdAndStatus(showId, status);
    }

    /**
     * Configuration for a seat section
     */
    public record SectionConfig(String sectionName, int rows, int cols) {}
}
