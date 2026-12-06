package com.interviewplatform.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.interviewplatform.entity.InterviewType;

public final class DashboardDtos {

    private DashboardDtos() {
    }

    public record UpcomingInterview(Long id, String companyName, String jobRole, LocalDateTime interviewAt,
                                    InterviewType type, long daysLeft) {
    }

    public record DayProgress(LocalDate date, int plannedMinutes, int completedMinutes, int tasksTotal,
                              int tasksCompleted) {
    }

    public record ActivityItem(String kind, String title, Instant at) {
    }

    public record Dashboard(String fullName, long totalInterviews, long upcomingInterviewCount,
                            List<UpcomingInterview> upcomingInterviews, UpcomingInterview nextInterview,
                            long completedTasks, long pendingTasks, long missedTasks, int preparationPercent,
                            DayProgress today, List<DayProgress> weekly, int currentStreak, List<ActivityItem> recentActivity) {
    }

    public record ProgressOverview(int currentStreak, int longestStreak, long totalCompletedTasks,
                                   long totalMinutesStudied, long missedTasks, long questionsCompleted,
                                   long bookmarks, long weakQuestions, List<DayProgress> history,
                                   List<LibraryDtos.CategoryProgress> categories) {
    }
}
