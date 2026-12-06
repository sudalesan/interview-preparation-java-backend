package com.interviewplatform.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import com.interviewplatform.entity.LearningMethod;
import com.interviewplatform.entity.PlanStatus;
import com.interviewplatform.entity.SkillLevel;
import com.interviewplatform.entity.TaskStatus;
import com.interviewplatform.entity.TaskType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class PlanDtos {

    private PlanDtos() {
    }

    public record GeneratePlanRequest(
            @Size(max = 160) String title,
            Long interviewId,
            LocalDate targetDate,
            @Min(value = 15, message = "Study at least 15 minutes per day") @Max(value = 720, message = "At most 12 hours per day") int dailyMinutes,
            @NotNull(message = "Skill level is required") SkillLevel skillLevel,
            @NotEmpty(message = "Select at least one subject") List<Long> subjectIds,
            @NotEmpty(message = "Select at least one learning method") Set<LearningMethod> methods) {
    }

    public record PlanSummary(Long id, String title, LocalDate startDate, LocalDate targetDate, PlanStatus status,
                              int dailyMinutes, SkillLevel skillLevel, Long interviewId, long totalTasks,
                              long completedTasks, int percentComplete) {
    }

    public record TaskDto(Long id, Long planId, LocalDate taskDate, TaskType taskType, String title,
                          String description, Long topicId, int durationMinutes, int sortOrder, TaskStatus status,
                          Instant completedAt, boolean missed) {
    }

    public record PlanDetail(PlanSummary summary, List<Long> subjectIds, List<LearningMethod> methods,
                             List<String> warnings, List<TaskDto> tasks) {
    }

    public record TaskRequest(
            @NotNull(message = "Date is required") LocalDate taskDate,
            TaskType taskType,
            @NotBlank(message = "Title is required") @Size(max = 200) String title,
            @Size(max = 2000) String description,
            @Min(5) @Max(720) int durationMinutes) {
    }

    public record TaskStatusRequest(boolean completed) {
    }
}
