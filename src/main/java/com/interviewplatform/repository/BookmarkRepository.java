package com.interviewplatform.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interviewplatform.entity.Bookmark;

public interface BookmarkRepository extends JpaRepository<Bookmark, Long> {

    Optional<Bookmark> findByUserIdAndQuestionId(Long userId, Long questionId);

    List<Bookmark> findByUserIdAndQuestionIdIn(Long userId, Collection<Long> questionIds);

    long countByUserId(Long userId);
}
