package com.interviewplatform.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interviewplatform.entity.LearningPreference;

public interface LearningPreferenceRepository extends JpaRepository<LearningPreference, Long> {

    List<LearningPreference> findByUserId(Long userId);

    void deleteByUserId(Long userId);
}
