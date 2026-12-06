package com.interviewplatform.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.interviewplatform.entity.LearningTopic;

public interface LearningTopicRepository extends JpaRepository<LearningTopic, Long> {

    List<LearningTopic> findByCategoryIdOrderBySortOrderAsc(Long categoryId);

    List<LearningTopic> findByCategoryIdInOrderByCategoryIdAscSortOrderAsc(Collection<Long> categoryIds);

    @Query("select t.categoryId, count(t) from LearningTopic t group by t.categoryId")
    List<Object[]> countByCategory();
}
