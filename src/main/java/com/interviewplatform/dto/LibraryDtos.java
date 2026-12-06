package com.interviewplatform.dto;

import com.interviewplatform.entity.Difficulty;
import com.interviewplatform.entity.QuestionType;

public final class LibraryDtos {

    private LibraryDtos() {
    }

    public record CategoryDto(Long id, String name, String slug, String description, long topicCount,
                              long questionCount) {
    }

    /** content is only filled for the single-topic endpoint. */
    public record TopicDto(Long id, Long categoryId, String categoryName, String title, String summary,
                           String content, Difficulty difficulty, int estimatedMinutes) {
    }

    /** answer and explanation are only filled for the single-question endpoint. */
    public record QuestionDto(Long id, Long categoryId, String categoryName, Long topicId, String topicTitle,
                              QuestionType questionType, Difficulty difficulty, String question, String answer,
                              String explanation, boolean bookmarked, boolean completed, boolean weak) {
    }

    public record QuestionProgressRequest(Boolean completed, Boolean weak) {
    }

    public record CategoryProgress(Long categoryId, String name, long totalQuestions, long completedQuestions,
                                   long weakQuestions) {
    }
}
