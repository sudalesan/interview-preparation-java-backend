package com.interviewplatform.service.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.interviewplatform.entity.Difficulty;
import com.interviewplatform.entity.LearningMethod;
import com.interviewplatform.entity.SkillLevel;
import com.interviewplatform.entity.TaskType;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.PlannedTask;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.RepackItem;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.Request;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.Result;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.TopicInfo;

class StudyPlanGeneratorTest {

    private static final LocalDate START = LocalDate.of(2026, 12, 4);

    private static List<TopicInfo> topics(int n, int minutes) {
        List<TopicInfo> list = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            list.add(new TopicInfo((long) i, "Topic " + i, i <= n / 2 ? "Java" : "SQL",
                    i % 3 == 0 ? Difficulty.BEGINNER : Difficulty.INTERMEDIATE, minutes));
        }
        return list;
    }

    private static Result generate(int days, int daily, SkillLevel level, int topicCount, Set<LearningMethod> methods) {
        return StudyPlanGenerator.generate(new Request(START, START.plusDays(days), daily, level, topics(topicCount, 45), methods));
    }

    private static final Set<LearningMethod> ALL = EnumSet.allOf(LearningMethod.class);
    private static final Set<LearningMethod> READING = EnumSet.of(LearningMethod.READING);

    @Test
    void everyTaskIsInsideThePreparationWindowAndTheFinalDayIsFinalRevision() {
        Result r = generate(30, 120, SkillLevel.INTERMEDIATE, 10, ALL);
        LocalDate last = START.plusDays(29);
        assertThat(r.tasks()).allMatch(t -> !t.date().isBefore(START) && !t.date().isAfter(last));
        List<PlannedTask> finals = r.tasks().stream().filter(t -> t.type() == TaskType.FINAL_REVISION).toList();
        assertThat(finals).hasSize(1);
        assertThat(finals.get(0).date()).isEqualTo(last);
    }

    @Test
    void noDayExceedsTheDailyBudget() {
        for (int daily : new int[] {30, 60, 120, 240}) {
            Result r = generate(14, daily, SkillLevel.BEGINNER, 20, ALL);
            Map<LocalDate, Integer> perDay = r.tasks().stream()
                    .collect(Collectors.groupingBy(PlannedTask::date, Collectors.summingInt(PlannedTask::minutes)));
            assertThat(perDay.values()).allMatch(m -> m <= daily);
        }
    }

    @Test
    void onlySelectedLearningMethodsAreScheduled() {
        Result r = generate(14, 90, SkillLevel.BEGINNER, 8, READING);
        assertThat(r.tasks()).allMatch(t -> t.type() == TaskType.STUDY || t.type() == TaskType.FINAL_REVISION);
        Result coding = generate(14, 90, SkillLevel.BEGINNER, 8, EnumSet.of(LearningMethod.CODING, LearningMethod.QUIZ));
        assertThat(coding.tasks().stream().map(PlannedTask::type).collect(Collectors.toSet()))
                .containsOnly(TaskType.CODING, TaskType.QUIZ, TaskType.FINAL_REVISION);
    }

    @Test
    void mockInterviewsAndRevisionOnlyWhenSelected() {
        Result without = generate(20, 120, SkillLevel.INTERMEDIATE, 8, READING);
        assertThat(without.tasks()).noneMatch(t -> t.type() == TaskType.MOCK_INTERVIEW || t.type() == TaskType.REVISION);
        Result with = generate(20, 120, SkillLevel.INTERMEDIATE, 8, ALL);
        assertThat(with.tasks()).anyMatch(t -> t.type() == TaskType.MOCK_INTERVIEW);
        assertThat(with.tasks()).anyMatch(t -> t.type() == TaskType.REVISION);
        assertThat(with.tasks()).anyMatch(t -> t.type() == TaskType.MOCK_INTERVIEW && t.date().equals(START.plusDays(18)));
    }

    @Test
    void tooMuchContentShortensDurationsThenSkipsTopicsWithAWarning() {
        Result r = generate(5, 60, SkillLevel.INTERMEDIATE, 40, ALL);
        assertThat(r.warnings()).anyMatch(w -> w.contains("shortened"));
        assertThat(r.warnings()).anyMatch(w -> w.contains("Skipped"));
        assertThat(r.tasks()).allMatch(t -> t.minutes() >= 5 && t.minutes() % 5 == 0);
    }

    @Test
    void interviewTomorrowGivesAOneDayCrashPlan() {
        Result r = generate(1, 120, SkillLevel.BEGINNER, 6, EnumSet.of(LearningMethod.READING, LearningMethod.QUESTIONS));
        assertThat(r.warnings()).anyMatch(w -> w.contains("tomorrow"));
        assertThat(r.tasks()).allMatch(t -> t.date().equals(START));
        assertThat(r.tasks()).anyMatch(t -> t.type() == TaskType.FINAL_REVISION);
        assertThat(r.tasks().stream().mapToInt(PlannedTask::minutes).sum()).isLessThanOrEqualTo(120);
    }

    @Test
    void advancedLevelShortensTopicsComparedWithBeginner() {
        int beginner = generate(60, 120, SkillLevel.BEGINNER, 6, READING).tasks().stream()
                .filter(t -> t.type() == TaskType.STUDY).mapToInt(PlannedTask::minutes).sum();
        int advanced = generate(60, 120, SkillLevel.ADVANCED, 6, READING).tasks().stream()
                .filter(t -> t.type() == TaskType.STUDY).mapToInt(PlannedTask::minutes).sum();
        assertThat(advanced).isLessThan(beginner);
    }

    @Test
    void longTopicsAreSplitAcrossDays() {
        Result r = StudyPlanGenerator.generate(new Request(START, START.plusDays(10), 30, SkillLevel.INTERMEDIATE,
                List.of(new TopicInfo(1L, "Big", "Java", Difficulty.INTERMEDIATE, 90)), READING));
        assertThat(r.tasks().stream().filter(t -> t.title().contains("part")).count()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void generationIsDeterministic() {
        assertThat(generate(30, 120, SkillLevel.INTERMEDIATE, 10, ALL).tasks())
                .isEqualTo(generate(30, 120, SkillLevel.INTERMEDIATE, 10, ALL).tasks());
    }

    @Test
    void invalidDateRangesAreRejected() {
        assertThatThrownBy(() -> StudyPlanGenerator.generate(new Request(START, START, 60, SkillLevel.BEGINNER, topics(2, 30), READING)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StudyPlanGenerator.generate(new Request(START, START.plusDays(400), 60, SkillLevel.BEGINNER, topics(2, 30), READING)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void repackKeepsOrderWithinTheWindowAndRespectsMinutesAlreadyUsed() {
        List<RepackItem> items = new ArrayList<>();
        for (long i = 1; i <= 8; i++) {
            items.add(new RepackItem(i, 45));
        }
        StudyPlanGenerator.RepackResult r = StudyPlanGenerator.repack(items, START, START.plusDays(5), 90, Map.of(START, 45));
        assertThat(r.newDates().values()).allMatch(d -> !d.isBefore(START) && !d.isAfter(START.plusDays(5)));
        Map<LocalDate, Integer> load = new HashMap<>();
        r.newDates().forEach((id, d) -> load.merge(d, 45, Integer::sum));
        assertThat(load.get(START) + 45).isLessThanOrEqualTo(90);
        assertThat(r.warnings()).isEmpty();
    }

    @Test
    void repackWarnsAndUsesTheLastDayWhenTasksDoNotFit() {
        List<RepackItem> items = new ArrayList<>();
        for (long i = 1; i <= 8; i++) {
            items.add(new RepackItem(i, 45));
        }
        StudyPlanGenerator.RepackResult r = StudyPlanGenerator.repack(items, START, START.plusDays(1), 90, Map.of());
        assertThat(r.warnings()).isNotEmpty();
        assertThat(r.newDates().values()).allMatch(d -> !d.isAfter(START.plusDays(1)));
    }
}
