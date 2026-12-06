package com.interviewplatform.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interviewplatform.entity.StudyPlanTask;
import com.interviewplatform.entity.TaskStatus;

public interface StudyPlanTaskRepository extends JpaRepository<StudyPlanTask, Long> {

    Optional<StudyPlanTask> findByIdAndUserId(Long id, Long userId);

    List<StudyPlanTask> findByPlanIdAndUserIdOrderByTaskDateAscSortOrderAsc(Long planId, Long userId);

    List<StudyPlanTask> findByPlanIdAndUserIdAndStatusOrderByTaskDateAscSortOrderAscIdAsc(
            Long planId, Long userId, TaskStatus status);

    List<StudyPlanTask> findByUserIdAndTaskDateBetweenOrderByTaskDateAscSortOrderAsc(
            Long userId, LocalDate from, LocalDate to);

    List<StudyPlanTask> findByUserIdAndTaskDateOrderBySortOrderAscIdAsc(Long userId, LocalDate date);

    List<StudyPlanTask> findByUserIdAndStatusAndTaskDateLessThanOrderByTaskDateAscSortOrderAsc(
            Long userId, TaskStatus status, LocalDate before);

    List<StudyPlanTask> findByUserIdAndStatusOrderByCompletedAtDesc(Long userId, TaskStatus status, Pageable pageable);

    long countByUserIdAndStatus(Long userId, TaskStatus status);

    long countByUserIdAndStatusAndTaskDateLessThan(Long userId, TaskStatus status, LocalDate before);

    long countByUserIdAndTaskDate(Long userId, LocalDate date);

    void deleteByPlanIdAndStatus(Long planId, TaskStatus status);

    @Query("select t.planId, count(t), sum(case when t.status = :done then 1 else 0 end) from StudyPlanTask t where t.userId = :userId group by t.planId")
    List<Object[]> countsByPlan(@Param("userId") Long userId, @Param("done") TaskStatus done);

    @Query("select coalesce(sum(t.durationMinutes), 0) from StudyPlanTask t where t.userId = :userId and t.status = :status")
    long sumMinutes(@Param("userId") Long userId, @Param("status") TaskStatus status);

    @Query("select coalesce(max(t.sortOrder), 0) from StudyPlanTask t where t.planId = :planId and t.taskDate = :date")
    int maxSortOrder(@Param("planId") Long planId, @Param("date") LocalDate date);
}
