package com.interviewplatform.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interviewplatform.entity.PlanStatus;
import com.interviewplatform.entity.StudyPlan;

public interface StudyPlanRepository extends JpaRepository<StudyPlan, Long> {

    List<StudyPlan> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<StudyPlan> findByIdAndUserId(Long id, Long userId);

    List<StudyPlan> findByUserIdAndStatus(Long userId, PlanStatus status);
}
