package com.interviewplatform.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.interviewplatform.entity.Interview;
import com.interviewplatform.entity.InterviewStatus;

public interface InterviewRepository extends JpaRepository<Interview, Long>, JpaSpecificationExecutor<Interview> {

    Optional<Interview> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);

    long countByUserIdAndStatus(Long userId, InterviewStatus status);

    long countByUserIdAndStatusAndInterviewAtGreaterThanEqual(Long userId, InterviewStatus status, LocalDateTime from);

    List<Interview> findTop5ByUserIdAndStatusAndInterviewAtGreaterThanEqualOrderByInterviewAtAsc(
            Long userId, InterviewStatus status, LocalDateTime from);

    List<Interview> findByUserIdAndStatusAndInterviewAtBetweenOrderByInterviewAtAsc(
            Long userId, InterviewStatus status, LocalDateTime from, LocalDateTime to);
}
