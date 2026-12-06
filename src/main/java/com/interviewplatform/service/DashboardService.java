package com.interviewplatform.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.dto.DashboardDtos.ActivityItem;
import com.interviewplatform.dto.DashboardDtos.Dashboard;
import com.interviewplatform.dto.DashboardDtos.DayProgress;
import com.interviewplatform.dto.DashboardDtos.UpcomingInterview;
import com.interviewplatform.entity.Interview;
import com.interviewplatform.entity.InterviewStatus;
import com.interviewplatform.entity.StudyPlanTask;
import com.interviewplatform.entity.TaskStatus;
import com.interviewplatform.repository.InterviewRepository;
import com.interviewplatform.repository.StudyPlanTaskRepository;

/** Builds the dashboard from real database data. */
@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);

    private final InterviewRepository interviews;
    private final StudyPlanTaskRepository tasks;
    private final ProgressService progress;
    private final NotificationService notifications;
    private final UserService users;
    private final Clock clock;

    public DashboardService(InterviewRepository interviews, StudyPlanTaskRepository tasks, ProgressService progress,
                            NotificationService notifications, UserService users, Clock clock) {
        this.interviews = interviews;
        this.tasks = tasks;
        this.progress = progress;
        this.notifications = notifications;
        this.users = users;
        this.clock = clock;
    }

    @Transactional
    public Dashboard build(Long userId) {
        try {
            notifications.generateFor(userId);
        } catch (RuntimeException ex) {
            log.warn("Could not refresh notifications for user {}", userId, ex);
        }
        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);

        List<Interview> upcoming = interviews.findTop5ByUserIdAndStatusAndInterviewAtGreaterThanEqualOrderByInterviewAtAsc(
                userId, InterviewStatus.SCHEDULED, now.minusHours(2));
        List<UpcomingInterview> upcomingDtos = upcoming.stream().map(i -> new UpcomingInterview(i.getId(),
                i.getCompanyName(), i.getJobRole(), i.getInterviewAt(), i.getType(),
                ChronoUnit.DAYS.between(today, i.getInterviewAt().toLocalDate()))).toList();

        long completed = tasks.countByUserIdAndStatus(userId, TaskStatus.COMPLETED);
        long pending = tasks.countByUserIdAndStatus(userId, TaskStatus.PENDING);
        long missed = tasks.countByUserIdAndStatusAndTaskDateLessThan(userId, TaskStatus.PENDING, today);
        int percent = completed + pending == 0 ? 0 : (int) (completed * 100 / (completed + pending));

        List<DayProgress> weekly = progress.range(userId, today.minusDays(6), today);
        DayProgress todayProgress = weekly.get(weekly.size() - 1);

        List<ActivityItem> activity = tasks.findByUserIdAndStatusOrderByCompletedAtDesc(userId, TaskStatus.COMPLETED,
                PageRequest.of(0, 10)).stream().map(this::toActivity).toList();

        return new Dashboard(users.find(userId).getFullName(), interviews.countByUserId(userId),
                interviews.countByUserIdAndStatusAndInterviewAtGreaterThanEqual(userId, InterviewStatus.SCHEDULED, now.minusHours(2)),
                upcomingDtos, upcomingDtos.isEmpty() ? null : upcomingDtos.get(0), completed, pending, missed, percent,
                todayProgress, weekly, progress.currentStreak(progress.studyDays(userId)), activity);
    }

    private ActivityItem toActivity(StudyPlanTask t) {
        return new ActivityItem("TASK_COMPLETED", "Completed: " + t.getTitle(), t.getCompletedAt());
    }
}
