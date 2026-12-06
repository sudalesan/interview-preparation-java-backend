package com.interviewplatform.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interviewplatform.entity.InterviewQuestion;

public interface InterviewQuestionRepository
        extends JpaRepository<InterviewQuestion, Long>, JpaSpecificationExecutor<InterviewQuestion> {

    @Query("select q.categoryId, count(q) from InterviewQuestion q group by q.categoryId")
    List<Object[]> countByCategory();

    @Query(value = "select q from InterviewQuestion q join Bookmark b on b.questionId = q.id where b.userId = :userId order by b.createdAt desc",
            countQuery = "select count(b) from Bookmark b where b.userId = :userId")
    Page<InterviewQuestion> findBookmarked(@Param("userId") Long userId, Pageable pageable);

    @Query(value = "select q from InterviewQuestion q join QuestionProgress p on p.questionId = q.id where p.userId = :userId and p.weak = true order by p.updatedAt desc",
            countQuery = "select count(p) from QuestionProgress p where p.userId = :userId and p.weak = true")
    Page<InterviewQuestion> findWeak(@Param("userId") Long userId, Pageable pageable);
}
