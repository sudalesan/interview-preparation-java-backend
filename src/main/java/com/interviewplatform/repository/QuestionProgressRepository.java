package com.interviewplatform.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interviewplatform.entity.QuestionProgress;

public interface QuestionProgressRepository extends JpaRepository<QuestionProgress, Long> {

    Optional<QuestionProgress> findByUserIdAndQuestionId(Long userId, Long questionId);

    List<QuestionProgress> findByUserIdAndQuestionIdIn(Long userId, Collection<Long> questionIds);

    long countByUserIdAndCompletedTrue(Long userId);

    long countByUserIdAndWeakTrue(Long userId);

    @Query("select q.categoryId, count(p) from QuestionProgress p join InterviewQuestion q on q.id = p.questionId where p.userId = :userId and p.weak = true group by q.categoryId")
    List<Object[]> weakCountByCategory(@Param("userId") Long userId);

    @Query("select q.categoryId, count(p) from QuestionProgress p join InterviewQuestion q on q.id = p.questionId where p.userId = :userId and p.completed = true group by q.categoryId")
    List<Object[]> completedCountByCategory(@Param("userId") Long userId);
}
