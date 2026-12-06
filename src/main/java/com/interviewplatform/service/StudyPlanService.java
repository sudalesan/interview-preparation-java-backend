package com.interviewplatform.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.dto.PlanDtos.GeneratePlanRequest;
import com.interviewplatform.dto.PlanDtos.PlanDetail;
import com.interviewplatform.dto.PlanDtos.PlanSummary;
import com.interviewplatform.dto.PlanDtos.TaskDto;
import com.interviewplatform.dto.PlanDtos.TaskRequest;
import com.interviewplatform.entity.Interview;
import com.interviewplatform.entity.LearningCategory;
import com.interviewplatform.entity.LearningMethod;
import com.interviewplatform.entity.LearningTopic;
import com.interviewplatform.entity.PlanStatus;
import com.interviewplatform.entity.SkillLevel;
import com.interviewplatform.entity.StudyPlan;
import com.interviewplatform.entity.StudyPlanTask;
import com.interviewplatform.entity.TaskStatus;
import com.interviewplatform.entity.TaskType;
import com.interviewplatform.exception.BadRequestException;
import com.interviewplatform.exception.ResourceNotFoundException;
import com.interviewplatform.mapper.Mappers;
import com.interviewplatform.repository.InterviewRepository;
import com.interviewplatform.repository.LearningCategoryRepository;
import com.interviewplatform.repository.LearningTopicRepository;
import com.interviewplatform.repository.StudyPlanRepository;
import com.interviewplatform.repository.StudyPlanTaskRepository;
import com.interviewplatform.service.scheduling.StudyPlanGenerator;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.PlannedTask;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.RepackItem;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.RepackResult;
import com.interviewplatform.service.scheduling.StudyPlanGenerator.TopicInfo;

@Service
public class StudyPlanService {

    private final StudyPlanRepository plans;
    private final StudyPlanTaskRepository tasks;
    private final LearningCategoryRepository categories;
    private final LearningTopicRepository topics;
    private final InterviewRepository interviews;
    private final ProgressService progress;
    private final Clock clock;

    public StudyPlanService(StudyPlanRepository plans, StudyPlanTaskRepository tasks,
                            LearningCategoryRepository categories, LearningTopicRepository topics,
                            InterviewRepository interviews, ProgressService progress, Clock clock) {
        this.plans = plans;
        this.tasks = tasks;
        this.categories = categories;
        this.topics = topics;
        this.interviews = interviews;
        this.progress = progress;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ generate / read

    @Transactional
    public PlanDetail generate(Long userId, GeneratePlanRequest r) {
        LocalDate today = LocalDate.now(clock);
        Long interviewId = null;
        LocalDate target;
        String defaultTitle = "Interview preparation plan";
        if (r.interviewId() != null) {
            Interview interview = interviews.findByIdAndUserId(r.interviewId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Interview not found."));
            target = interview.getInterviewAt().toLocalDate();
            interviewId = interview.getId();
            defaultTitle = "Preparation for " + interview.getCompanyName();
        } else if (r.targetDate() != null) {
            target = r.targetDate();
        } else {
            throw new BadRequestException("Select an interview or enter the interview date.");
        }
        if (!target.isAfter(today)) {
            throw new BadRequestException("The interview date must be after today.");
        }
        List<Long> subjectIds = r.subjectIds().stream().distinct().toList();
        Map<Long, LearningCategory> categoryById = categories.findAllById(subjectIds).stream()
                .collect(Collectors.toMap(LearningCategory::getId, c -> c));
        if (categoryById.size() != subjectIds.size()) {
            throw new BadRequestException("One or more selected subjects do not exist.");
        }
        List<TopicInfo> infos = topicInfos(subjectIds, categoryById, Set.of());
        StudyPlanGenerator.Result result = StudyPlanGenerator.generate(new StudyPlanGenerator.Request(
                today, target, r.dailyMinutes(), r.skillLevel(), infos, r.methods()));

        StudyPlan plan = new StudyPlan();
        plan.setUserId(userId);
        plan.setInterviewId(interviewId);
        plan.setTitle(r.title() == null || r.title().isBlank() ? defaultTitle : r.title().trim());
        plan.setStartDate(today);
        plan.setTargetDate(target);
        plan.setDailyMinutes(r.dailyMinutes());
        plan.setSkillLevel(r.skillLevel());
        plan.setSubjects(subjectIds.stream().map(String::valueOf).collect(Collectors.joining(",")));
        plan.setMethods(r.methods().stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
        plan = plans.save(plan);

        saveTasks(userId, plan.getId(), result.tasks());
        recalc(userId, result.tasks().stream().map(PlannedTask::date).collect(Collectors.toSet()));
        return detail(userId, plan, result.warnings());
    }

    @Transactional(readOnly = true)
    public List<PlanSummary> list(Long userId) {
        Map<Long, long[]> counts = new HashMap<>();
        for (Object[] row : tasks.countsByPlan(userId, TaskStatus.COMPLETED)) {
            counts.put((Long) row[0], new long[] {((Number) row[1]).longValue(), ((Number) row[2]).longValue()});
        }
        return plans.findByUserIdOrderByCreatedAtDesc(userId).stream().map(p -> {
            long[] c = counts.getOrDefault(p.getId(), new long[] {0, 0});
            return summary(p, c[0], c[1]);
        }).toList();
    }

    @Transactional(readOnly = true)
    public PlanDetail get(Long userId, Long planId) {
        return detail(userId, findPlan(userId, planId), List.of());
    }

    @Transactional
    public void delete(Long userId, Long planId) {
        StudyPlan plan = findPlan(userId, planId);
        Set<LocalDate> dates = tasks.findByPlanIdAndUserIdOrderByTaskDateAscSortOrderAsc(planId, userId).stream()
                .map(StudyPlanTask::getTaskDate).collect(Collectors.toSet());
        plans.delete(plan);
        plans.flush();
        recalc(userId, dates);
    }

    // ------------------------------------------------------------------ regenerate / reschedule

    /** Replaces all pending tasks with a fresh schedule from today; completed tasks (and their topics) are kept. */
    @Transactional
    public PlanDetail regenerate(Long userId, Long planId) {
        StudyPlan plan = findPlan(userId, planId);
        LocalDate today = LocalDate.now(clock);
        if (!plan.getTargetDate().isAfter(today)) {
            throw new BadRequestException("The interview date is today or has passed, so there is nothing left to schedule.");
        }
        List<StudyPlanTask> existing = tasks.findByPlanIdAndUserIdOrderByTaskDateAscSortOrderAsc(planId, userId);
        Set<LocalDate> affected = existing.stream().filter(t -> t.getStatus() == TaskStatus.PENDING)
                .map(StudyPlanTask::getTaskDate).collect(Collectors.toCollection(HashSet::new));
        Set<Long> doneTopics = existing.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED && t.getTopicId() != null)
                .map(StudyPlanTask::getTopicId).collect(Collectors.toSet());
        tasks.deleteByPlanIdAndStatus(planId, TaskStatus.PENDING);
        tasks.flush();

        List<Long> subjectIds = parseIds(plan.getSubjects());
        Map<Long, LearningCategory> categoryById = categories.findAllById(subjectIds).stream()
                .collect(Collectors.toMap(LearningCategory::getId, c -> c));
        List<TopicInfo> infos = topicInfos(subjectIds, categoryById, doneTopics);
        StudyPlanGenerator.Result result = StudyPlanGenerator.generate(new StudyPlanGenerator.Request(
                today, plan.getTargetDate(), plan.getDailyMinutes(), plan.getSkillLevel(), infos, parseMethods(plan.getMethods())));
        List<String> warnings = new ArrayList<>(result.warnings());
        if (!doneTopics.isEmpty()) {
            warnings.add("Topics you already completed were not repeated.");
        }
        saveTasks(userId, planId, result.tasks());
        affected.addAll(result.tasks().stream().map(PlannedTask::date).toList());
        recalc(userId, affected);
        refreshStatus(plan);
        return detail(userId, plan, warnings);
    }

    /** Moves overdue and upcoming pending tasks into the remaining days before the interview. */
    @Transactional
    public PlanDetail reschedule(Long userId, Long planId) {
        StudyPlan plan = findPlan(userId, planId);
        LocalDate today = LocalDate.now(clock);
        List<StudyPlanTask> all = tasks.findByPlanIdAndUserIdOrderByTaskDateAscSortOrderAsc(planId, userId);
        List<StudyPlanTask> pending = all.stream().filter(t -> t.getStatus() == TaskStatus.PENDING).toList();
        boolean hasOverdue = pending.stream().anyMatch(t -> t.getTaskDate().isBefore(today)
                && t.getTaskType() != TaskType.FINAL_REVISION);
        if (!hasOverdue) {
            return detail(userId, plan, List.of("There are no overdue tasks to reschedule."));
        }
        List<StudyPlanTask> movable = pending.stream().filter(t -> t.getTaskType() != TaskType.FINAL_REVISION).toList();
        LocalDate lastDate = plan.getTargetDate().minusDays(2);
        if (lastDate.isBefore(today)) {
            lastDate = today;
        }
        Map<LocalDate, Integer> used = new HashMap<>();
        for (StudyPlanTask t : all) {
            boolean fixed = t.getStatus() == TaskStatus.COMPLETED || t.getTaskType() == TaskType.FINAL_REVISION;
            if (fixed && !t.getTaskDate().isBefore(today)) {
                used.merge(t.getTaskDate(), t.getDurationMinutes(), Integer::sum);
            }
        }
        List<RepackItem> items = movable.stream().map(t -> new RepackItem(t.getId(), t.getDurationMinutes())).toList();
        RepackResult repacked = StudyPlanGenerator.repack(items, today, lastDate, plan.getDailyMinutes(), used);

        Set<LocalDate> affected = new HashSet<>();
        Map<LocalDate, Integer> order = new HashMap<>();
        for (StudyPlanTask t : movable) {
            LocalDate newDate = repacked.newDates().get(t.getId());
            affected.add(t.getTaskDate());
            affected.add(newDate);
            t.setTaskDate(newDate);
            int next = order.merge(newDate, 1, Integer::sum);
            t.setSortOrder(100 + next);
        }
        tasks.saveAll(movable);
        recalc(userId, affected);
        return detail(userId, plan, repacked.warnings());
    }

    // ------------------------------------------------------------------ tasks

    @Transactional
    public TaskDto setTaskCompleted(Long userId, Long taskId, boolean completed) {
        StudyPlanTask t = findTask(userId, taskId);
        t.setStatus(completed ? TaskStatus.COMPLETED : TaskStatus.PENDING);
        t.setCompletedAt(completed ? Instant.now() : null);
        tasks.save(t);
        progress.recalculate(userId, t.getTaskDate());
        plans.findByIdAndUserId(t.getPlanId(), userId).ifPresent(this::refreshStatus);
        return toDto(t);
    }

    @Transactional
    public TaskDto addTask(Long userId, Long planId, TaskRequest r) {
        StudyPlan plan = findPlan(userId, planId);
        validateDate(plan, r.taskDate());
        StudyPlanTask t = new StudyPlanTask();
        t.setPlanId(planId);
        t.setUserId(userId);
        apply(t, r);
        t.setSortOrder(tasks.maxSortOrder(planId, r.taskDate()) + 1);
        tasks.save(t);
        progress.recalculate(userId, t.getTaskDate());
        refreshStatus(plan);
        return toDto(t);
    }

    @Transactional
    public TaskDto updateTask(Long userId, Long taskId, TaskRequest r) {
        StudyPlanTask t = findTask(userId, taskId);
        StudyPlan plan = findPlan(userId, t.getPlanId());
        validateDate(plan, r.taskDate());
        LocalDate oldDate = t.getTaskDate();
        apply(t, r);
        tasks.save(t);
        recalc(userId, Set.of(oldDate, t.getTaskDate()));
        return toDto(t);
    }

    @Transactional
    public void deleteTask(Long userId, Long taskId) {
        StudyPlanTask t = findTask(userId, taskId);
        LocalDate date = t.getTaskDate();
        Long planId = t.getPlanId();
        tasks.delete(t);
        tasks.flush();
        progress.recalculate(userId, date);
        plans.findByIdAndUserId(planId, userId).ifPresent(this::refreshStatus);
    }

    @Transactional(readOnly = true)
    public List<TaskDto> tasksForDate(Long userId, LocalDate date) {
        return tasks.findByUserIdAndTaskDateOrderBySortOrderAscIdAsc(userId, date).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<TaskDto> tasksBetween(Long userId, LocalDate from, LocalDate to) {
        if (to.isBefore(from) || from.plusDays(92).isBefore(to)) {
            throw new BadRequestException("Choose a date range of at most 92 days.");
        }
        return tasks.findByUserIdAndTaskDateBetweenOrderByTaskDateAscSortOrderAsc(userId, from, to).stream()
                .map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<TaskDto> missedTasks(Long userId) {
        return tasks.findByUserIdAndStatusAndTaskDateLessThanOrderByTaskDateAscSortOrderAsc(
                userId, TaskStatus.PENDING, LocalDate.now(clock)).stream().map(this::toDto).toList();
    }

    // ------------------------------------------------------------------ helpers

    private StudyPlan findPlan(Long userId, Long planId) {
        return plans.findByIdAndUserId(planId, userId).orElseThrow(() -> new ResourceNotFoundException("Study plan not found."));
    }

    private StudyPlanTask findTask(Long userId, Long taskId) {
        return tasks.findByIdAndUserId(taskId, userId).orElseThrow(() -> new ResourceNotFoundException("Task not found."));
    }

    private void validateDate(StudyPlan plan, LocalDate date) {
        if (date.isBefore(plan.getStartDate()) || date.isAfter(plan.getTargetDate())) {
            throw new BadRequestException("The task date must be between the plan start date and the interview date.");
        }
    }

    private void apply(StudyPlanTask t, TaskRequest r) {
        t.setTaskDate(r.taskDate());
        t.setTaskType(r.taskType() == null ? (t.getTaskType() == null ? TaskType.CUSTOM : t.getTaskType()) : r.taskType());
        t.setTitle(r.title().trim());
        t.setDescription(r.description() == null || r.description().isBlank() ? null : r.description().trim());
        t.setDurationMinutes(r.durationMinutes());
    }

    private void saveTasks(Long userId, Long planId, List<PlannedTask> planned) {
        List<StudyPlanTask> entities = new ArrayList<>();
        for (PlannedTask p : planned) {
            StudyPlanTask t = new StudyPlanTask();
            t.setPlanId(planId);
            t.setUserId(userId);
            t.setTopicId(p.topicId());
            t.setTaskDate(p.date());
            t.setTaskType(p.type());
            t.setTitle(p.title().length() > 200 ? p.title().substring(0, 200) : p.title());
            t.setDescription(p.description());
            t.setDurationMinutes(p.minutes());
            t.setSortOrder(p.sortOrder());
            entities.add(t);
        }
        tasks.saveAll(entities);
    }

    private void recalc(Long userId, Set<LocalDate> dates) {
        for (LocalDate d : dates) {
            progress.recalculate(userId, d);
        }
    }

    private void refreshStatus(StudyPlan plan) {
        List<StudyPlanTask> list = tasks.findByPlanIdAndUserIdOrderByTaskDateAscSortOrderAsc(plan.getId(), plan.getUserId());
        long done = list.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        PlanStatus next = !list.isEmpty() && done == list.size() ? PlanStatus.COMPLETED
                : (plan.getStatus() == PlanStatus.COMPLETED ? PlanStatus.ACTIVE : plan.getStatus());
        if (next != plan.getStatus()) {
            plan.setStatus(next);
            plans.save(plan);
        }
    }

    private List<TopicInfo> topicInfos(List<Long> subjectIds, Map<Long, LearningCategory> categoryById, Set<Long> exclude) {
        Map<Long, List<LearningTopic>> byCategory = new LinkedHashMap<>();
        for (LearningTopic t : topics.findByCategoryIdInOrderByCategoryIdAscSortOrderAsc(subjectIds)) {
            byCategory.computeIfAbsent(t.getCategoryId(), k -> new ArrayList<>()).add(t);
        }
        List<TopicInfo> infos = new ArrayList<>();
        for (Long cid : subjectIds) {
            for (LearningTopic t : byCategory.getOrDefault(cid, List.of())) {
                if (!exclude.contains(t.getId())) {
                    infos.add(new TopicInfo(t.getId(), t.getTitle(), categoryById.get(cid).getName(),
                            t.getDifficulty(), t.getEstimatedMinutes()));
                }
            }
        }
        return infos;
    }

    private PlanDetail detail(Long userId, StudyPlan plan, List<String> warnings) {
        List<StudyPlanTask> list = tasks.findByPlanIdAndUserIdOrderByTaskDateAscSortOrderAsc(plan.getId(), userId);
        long done = list.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        LocalDate today = LocalDate.now(clock);
        List<TaskDto> dtos = list.stream().map(t -> Mappers.toTaskDto(t, today)).toList();
        return new PlanDetail(summary(plan, list.size(), done), parseIds(plan.getSubjects()),
                parseMethods(plan.getMethods()).stream().sorted().toList(), warnings, dtos);
    }

    private PlanSummary summary(StudyPlan p, long total, long done) {
        int percent = total == 0 ? 0 : (int) (done * 100 / total);
        return new PlanSummary(p.getId(), p.getTitle(), p.getStartDate(), p.getTargetDate(), p.getStatus(),
                p.getDailyMinutes(), p.getSkillLevel(), p.getInterviewId(), total, done, percent);
    }

    private TaskDto toDto(StudyPlanTask t) {
        return Mappers.toTaskDto(t, LocalDate.now(clock));
    }

    private static List<Long> parseIds(String csv) {
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).map(Long::valueOf).toList();
    }

    private static Set<LearningMethod> parseMethods(String csv) {
        Set<LearningMethod> set = EnumSet.noneOf(LearningMethod.class);
        for (String s : csv.split(",")) {
            if (!s.isBlank()) {
                set.add(LearningMethod.valueOf(s.trim()));
            }
        }
        return new LinkedHashSet<>(set);
    }
}
