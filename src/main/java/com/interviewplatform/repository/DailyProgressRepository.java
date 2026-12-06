package com.interviewplatform.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interviewplatform.entity.DailyProgress;

public interface DailyProgressRepository extends JpaRepository<DailyProgress, Long> {

    Optional<DailyProgress> findByUserIdAndProgressDate(Long userId, LocalDate date);

    List<DailyProgress> findByUserIdAndProgressDateBetweenOrderByProgressDateAsc(Long userId, LocalDate from, LocalDate to);
}
