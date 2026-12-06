package com.interviewplatform.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.dto.DashboardDtos.DayProgress;
import com.interviewplatform.dto.DashboardDtos.ProgressOverview;
import com.interviewplatform.entity.DailyProgress;
import com.interviewplatform.entity.StudyPlanTask;
import com.interviewplatform.entity.TaskStatus;
import com.interviewplatform.repository.BookmarkRepository;
import com.interviewplatform.repository.DailyProgressRepository;
import com.interviewplatform.repository.QuestionProgressRepository;
import com.interviewplatform.repository.StudyPlanTaskRepository;

/** Daily progress rows, streaks and the progress overview. */
@Service
public class ProgressService {

    private final StudyPlanTaskRepository tasks;
    private final DailyProgressRepository daily;
    private final QuestionProgressRepository questionProgress;
    private final BookmarkRepository bookmarks;
    private final LibraryService library;
    private final Clock clock;

    public ProgressService(StudyPlanTaskRepository tasks, DailyProgressRepository daily,
                           QuestionProgressRepository questionProgress, BookmarkRepository bookmarks,
                           LibraryService library, Clock clock) {
        this.tasks = tasks;
        this.daily = daily;
        this.questionProgress = questionProgress;
        this.bookmarks = bookmarks;
        this.library = library;
        this.clock = clock;
    }

    /** Recomputes the stored totals for one day from the tasks scheduled on that day. */
    @Transactional
    public void recalculate(Long userId, LocalDate date) {
        List<StudyPlanTask> list = tasks.findByUserIdAndTaskDateOrderBySortOrderAscIdAsc(userId, date);
        DailyProgress row = daily.findByUserIdAndProgressDate(userId, date).orElse(null);
        if (list.isEmpty() && row == null) {
            return;
        }
        if (row == null) {
            row = new DailyProgress();
            row.setUserId(userId);
            row.setProgressDate(date);
        }
        int planned = 0;
        int done = 0;
        int completedCount = 0;
        for (StudyPlanTask t : list) {
            planned += t.getDurationMinutes();
            if (t.getStatus() == TaskStatus.COMPLETED) {
                done += t.getDurationMinutes();
                completedCount++;
            }
        }
        row.setPlannedMinutes(planned);
        row.setCompletedMinutes(done);
        row.setTasksTotal(list.size());
        row.setTasksCompleted(completedCount);
        daily.save(row);
    }

    @Transactional(readOnly = true)
    public List<DayProgress> range(Long userId, LocalDate from, LocalDate to) {
        Map<LocalDate, DailyProgress> byDate = new HashMap<>();
        for (DailyProgress d : daily.findByUserIdAndProgressDateBetweenOrderByProgressDateAsc(userId, from, to)) {
            byDate.put(d.getProgressDate(), d);
        }
        List<DayProgress> out = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            DailyProgress p = byDate.get(d);
            out.add(p == null ? new DayProgress(d, 0, 0, 0, 0)
                    : new DayProgress(d, p.getPlannedMinutes(), p.getCompletedMinutes(), p.getTasksTotal(), p.getTasksCompleted()));
        }
        return out;
    }

    /** Dates (in the application time zone) on which the user completed at least one task. */
    @Transactional(readOnly = true)
    public TreeSet<LocalDate> studyDays(Long userId) {
        TreeSet<LocalDate> days = new TreeSet<>();
        for (StudyPlanTask t : tasks.findByUserIdAndStatusOrderByCompletedAtDesc(userId, TaskStatus.COMPLETED,
                PageRequest.of(0, 1000))) {
            Instant at = t.getCompletedAt();
            if (at != null) {
                days.add(at.atZone(clock.getZone()).toLocalDate());
            }
        }
        return days;
    }

    public int currentStreak(TreeSet<LocalDate> days) {
        LocalDate today = LocalDate.now(clock);
        LocalDate cursor = days.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (days.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    public int longestStreak(TreeSet<LocalDate> days) {
        int best = 0;
        int run = 0;
        LocalDate prev = null;
        for (LocalDate d : days) {
            run = prev != null && prev.plusDays(1).equals(d) ? run + 1 : 1;
            best = Math.max(best, run);
            prev = d;
        }
        return best;
    }

    @Transactional(readOnly = true)
    public ProgressOverview overview(Long userId) {
        LocalDate today = LocalDate.now(clock);
        TreeSet<LocalDate> days = studyDays(userId);
        return new ProgressOverview(currentStreak(days), longestStreak(days),
                tasks.countByUserIdAndStatus(userId, TaskStatus.COMPLETED),
                tasks.sumMinutes(userId, TaskStatus.COMPLETED),
                tasks.countByUserIdAndStatusAndTaskDateLessThan(userId, TaskStatus.PENDING, today),
                questionProgress.countByUserIdAndCompletedTrue(userId), bookmarks.countByUserId(userId),
                questionProgress.countByUserIdAndWeakTrue(userId),
                range(userId, today.minusDays(29), today), library.categoryProgress(userId));
    }
}
