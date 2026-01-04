package com.example.seat_reservation.repository;

import com.example.seat_reservation.domain.entity.Show;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface ShowRepository extends JpaRepository<Show, Long> {

    List<Show> findByShowDateAfterOrderByShowDateAsc(LocalDateTime date);

    List<Show> findByShowDateBetween(LocalDateTime start, LocalDateTime end);
}
