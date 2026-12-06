package com.interviewplatform.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.dto.NotificationDtos.NotificationDto;
import com.interviewplatform.dto.PageResponse;
import com.interviewplatform.entity.Interview;
import com.interviewplatform.entity.InterviewStatus;
import com.interviewplatform.entity.Notification;
import com.interviewplatform.entity.NotificationType;
import com.interviewplatform.entity.StudyPlanTask;
import com.interviewplatform.entity.TaskStatus;
import com.interviewplatform.exception.ResourceNotFoundException;
import com.interviewplatform.mapper.Mappers;
import com.interviewplatform.repository.InterviewRepository;
import com.interviewplatform.repository.NotificationRepository;
import com.interviewplatform.repository.StudyPlanTaskRepository;

@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final InterviewRepository interviews;
    private final StudyPlanTaskRepository tasks;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, InterviewRepository interviews,
                               StudyPlanTaskRepository tasks, Clock clock) {
        this.notifications = notifications;
        this.interviews = interviews;
        this.tasks = tasks;
        this.clock = clock;
    }

    /** Creates the notification unless one with the same dedup key already exists for the user. */
    @Transactional
    public void createIfAbsent(Long userId, NotificationType type, String title, String message, String dedupKey) {
        if (notifications.existsByUserIdAndDedupKey(userId, dedupKey)) {
            return;
        }
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(message.length() > 1000 ? message.substring(0, 1000) : message);
        n.setDedupKey(dedupKey);
        try {
            notifications.saveAndFlush(n);
        } catch (DataIntegrityViolationException ignored) {
            // created concurrently
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> list(Long userId, boolean unreadOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        Page<Notification> result = unreadOnly ? notifications.findByUserIdAndReadFlagFalse(userId, pageable)
                : notifications.findByUserId(userId, pageable);
        return PageResponse.of(result, Mappers::toNotificationDto);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notifications.countByUserIdAndReadFlagFalse(userId);
    }

    @Transactional
    public NotificationDto setRead(Long userId, Long id, boolean read) {
        Notification n = notifications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        n.setReadFlag(read);
        return Mappers.toNotificationDto(notifications.save(n));
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notifications.markAllRead(userId);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        notifications.delete(notifications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found.")));
    }

    /**
     * Generates reminders from the user's real data: upcoming interviews (3 days, 1 day, today), the daily study
     * reminder, pending tasks in the evening and missed tasks. Safe to call repeatedly: dedup keys prevent repeats.
     */
    @Transactional
    public void generateFor(Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();

        List<Interview> soon = interviews.findByUserIdAndStatusAndInterviewAtBetweenOrderByInterviewAtAsc(
                userId, InterviewStatus.SCHEDULED, now.minusHours(1), now.plusDays(4));
        for (Interview i : soon) {
            long days = ChronoUnit.DAYS.between(today, i.getInterviewAt().toLocalDate());
            if (days == 0 || days == 1 || days == 3) {
                String when = days == 0 ? "today" : (days == 1 ? "tomorrow" : "in 3 days");
                createIfAbsent(userId, NotificationType.INTERVIEW_REMINDER,
                        "Interview " + when + ": " + i.getCompanyName(),
                        "Your " + i.getJobRole() + " interview at " + i.getCompanyName() + " is " + when
                                + " (" + i.getInterviewAt().toLocalDate() + " " + i.getInterviewAt().toLocalTime().withSecond(0).withNano(0) + ").",
                        "interview-" + i.getId() + "-d" + days);
            }
        }

        List<StudyPlanTask> todays = tasks.findByUserIdAndTaskDateOrderBySortOrderAscIdAsc(userId, today);
        long todayPending = todays.stream().filter(t -> t.getStatus() == TaskStatus.PENDING).count();
        int todayMinutes = todays.stream().filter(t -> t.getStatus() == TaskStatus.PENDING)
                .mapToInt(StudyPlanTask::getDurationMinutes).sum();
        if (!todays.isEmpty()) {
            createIfAbsent(userId, NotificationType.STUDY_REMINDER, "Today's study plan",
                    "You have " + todays.size() + " task(s) planned for today.", "study-" + today);
        }
        if (todayPending > 0 && now.getHour() >= 18) {
            createIfAbsent(userId, NotificationType.PENDING_TASKS, "Tasks still pending today",
                    todayPending + " task(s) (" + todayMinutes + " min) are still pending. A short session keeps your streak going.",
                    "pending-" + today);
        }
        long missed = tasks.countByUserIdAndStatusAndTaskDateLessThan(userId, TaskStatus.PENDING, today);
        if (missed > 0) {
            createIfAbsent(userId, NotificationType.MISSED_TASKS, "You have missed tasks",
                    missed + " task(s) from earlier days are not completed. Open your study plan and use Reschedule.",
                    "missed-" + today);
        }
    }
}
