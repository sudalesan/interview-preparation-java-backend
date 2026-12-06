package com.interviewplatform.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interviewplatform.entity.LearningCategory;

public interface LearningCategoryRepository extends JpaRepository<LearningCategory, Long> {

    List<LearningCategory> findAllByOrderBySortOrderAsc();
}
