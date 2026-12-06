package com.interviewplatform.service.scheduling;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.interviewplatform.entity.Difficulty;
import com.interviewplatform.entity.LearningMethod;
import com.interviewplatform.entity.SkillLevel;
import com.interviewplatform.entity.TaskType;

/**
 * Rule-based study scheduler (no AI). Pure Java so it can be unit tested without Spring.
 *
 * Rules:
 *  - Preparation days are startDate .. targetDate-1. The last day is a FINAL_REVISION day.
 *  - Topic durations are scaled by skill level (beginner x1.25, intermediate x1.0, advanced x0.75).
 *  - Each topic produces one task per selected per-topic method (reading, watching, coding, questions,
 *    quiz, practical); with none selected it defaults to reading.
 *  - MOCK_INTERVIEW adds a mock session the day before the final day and one every 7th day.
 *  - REVISION adds a revision session on every 4th study day covering the recent topics.
 *  - If the requested content does not fit into the available time, durations are shortened (down to 50%),
 *    then the remaining topics are skipped and a warning explains what was left out.
 */
public final class StudyPlanGenerator {

    public record TopicInfo(Long id, String title, String categoryName, Difficulty difficulty, int estimatedMinutes) {
    }

    public record Request(LocalDate startDate, LocalDate targetDate, int dailyMinutes, SkillLevel skillLevel,
                          List<TopicInfo> topics, Set<LearningMethod> methods) {
    }

    public record PlannedTask(LocalDate date, TaskType type, String title, String description, Long topicId,
                              int minutes, int sortOrder) {
    }

    public record Result(List<PlannedTask> tasks, List<String> warnings) {
    }

    /** An existing task to move during rescheduling. */
    public record RepackItem(Long taskId, int minutes) {
    }

    public record RepackResult(Map<Long, LocalDate> newDates, List<String> warnings) {
    }

    private static final Set<LearningMethod> TOPIC_METHODS = EnumSet.of(LearningMethod.READING,
            LearningMethod.WATCHING, LearningMethod.CODING, LearningMethod.QUESTIONS, LearningMethod.QUIZ,
            LearningMethod.PRACTICAL);

    private StudyPlanGenerator() {
    }

    public static Result generate(Request req) {
        long totalDays = ChronoUnit.DAYS.between(req.startDate(), req.targetDate());
        if (totalDays < 1) {
            throw new IllegalArgumentException("The interview date must be after the start date.");
        }
        if (totalDays > 366) {
            throw new IllegalArgumentException("Plans longer than one year are not supported.");
        }
        int daily = roundDown5(Math.max(15, Math.min(720, req.dailyMinutes())));
        int n = (int) totalDays;
        List<String> warnings = new ArrayList<>();
        List<PlannedTask> out = new ArrayList<>();

        boolean crashDay = n == 1;
        int workDays = crashDay ? 1 : n - 1;
        int[] capacity = new int[workDays];
        java.util.Arrays.fill(capacity, daily);

        // Final revision task.
        int finalMinutes = crashDay ? Math.max(15, roundDown5((int) (daily * 0.4))) : daily;
        if (crashDay) {
            capacity[0] = Math.max(0, daily - finalMinutes);
            warnings.add("Your interview is tomorrow, so this is a one-day crash plan focused on the essentials.");
        }

        // Reserved special sessions (per work day).
        Map<Integer, Integer> mockMinutesByDay = new LinkedHashMap<>();
        Map<Integer, Integer> revisionMinutesByDay = new LinkedHashMap<>();
        boolean wantsMock = req.methods().contains(LearningMethod.MOCK_INTERVIEW);
        boolean wantsRevision = req.methods().contains(LearningMethod.REVISION);
        int mockMinutes = Math.min(60, roundDown5((int) (daily * 0.6)));
        if (wantsMock && workDays >= 2 && mockMinutes >= 15) {
            for (int d = workDays - 1; d >= 1; d -= 7) {
                mockMinutesByDay.put(d, mockMinutes);
            }
        }
        int revMinutes = Math.max(15, roundDown5(Math.min(30, daily / 3)));
        if (wantsRevision && workDays >= 3 && daily >= 45) {
            for (int d = 3; d < workDays; d += 4) {
                int reserved = mockMinutesByDay.getOrDefault(d, 0) + revMinutes;
                if (reserved <= daily * 0.7) {
                    revisionMinutesByDay.put(d, revMinutes);
                }
            }
        }
        for (int d = 0; d < workDays; d++) {
            capacity[d] -= mockMinutesByDay.getOrDefault(d, 0) + revisionMinutesByDay.getOrDefault(d, 0);
        }
        long totalCapacity = 0;
        for (int c : capacity) {
            totalCapacity += Math.max(0, c);
        }

        // Topic work items.
        Set<LearningMethod> topicMethods = new LinkedHashSet<>();
        for (LearningMethod m : req.methods()) {
            if (TOPIC_METHODS.contains(m)) {
                topicMethods.add(m);
            }
        }
        if (topicMethods.isEmpty()) {
            topicMethods.add(LearningMethod.READING);
        }
        double levelFactor = switch (req.skillLevel()) {
            case BEGINNER -> 1.25;
            case INTERMEDIATE -> 1.0;
            case ADVANCED -> 0.75;
        };

        List<TopicInfo> topics = new ArrayList<>(req.topics());
        List<Item> items = buildItems(topics, topicMethods, levelFactor);
        long demand = items.stream().mapToLong(Item::minutes).sum();
        if (demand > totalCapacity && req.skillLevel() == SkillLevel.ADVANCED) {
            List<TopicInfo> filtered = new ArrayList<>();
            for (TopicInfo t : topics) {
                if (t.difficulty() != Difficulty.BEGINNER) {
                    filtered.add(t);
                }
            }
            if (!filtered.isEmpty() && filtered.size() < topics.size()) {
                warnings.add("Beginner-level topics were skipped because you selected an advanced skill level and time is limited.");
                topics = filtered;
                items = buildItems(topics, topicMethods, levelFactor);
                demand = items.stream().mapToLong(Item::minutes).sum();
            }
        }
        if (demand > totalCapacity && totalCapacity > 0) {
            double scale = Math.max(0.5, (double) totalCapacity / demand);
            List<Item> scaled = new ArrayList<>();
            for (Item it : items) {
                scaled.add(it.withMinutes(Math.max(10, roundDown5((int) (it.minutes() * scale)))));
            }
            items = scaled;
            warnings.add("Topic durations were shortened to fit your available study time.");
        }

        // Pack items sequentially into the work days, splitting items across days when needed.
        int dayIdx = 0;
        int[] left = capacity.clone();
        int[] order = new int[workDays];
        List<String> skipped = new ArrayList<>();
        Map<Integer, List<PlannedTask>> byDay = new LinkedHashMap<>();
        for (int itemIdx = 0; itemIdx < items.size(); itemIdx++) {
            Item it = items.get(itemIdx);
            int remaining = it.minutes();
            List<int[]> chunks = new ArrayList<>();
            int probe = dayIdx;
            while (remaining > 0 && probe < workDays) {
                if (left[probe] < 5) {
                    probe++;
                    continue;
                }
                int take = Math.min(left[probe], remaining);
                chunks.add(new int[] {probe, take});
                left[probe] -= take;
                remaining -= take;
                if (left[probe] < 5) {
                    probe++;
                }
            }
            if (remaining > 0) {
                // Out of capacity: give the partial chunks back and skip this item and every later one.
                for (int[] c : chunks) {
                    left[c[0]] += c[1];
                }
                for (int k = itemIdx; k < items.size(); k++) {
                    String label = items.get(k).topic().title();
                    if (!skipped.contains(label)) {
                        skipped.add(label);
                    }
                }
                break;
            }
            dayIdx = probe;
            for (int c = 0; c < chunks.size(); c++) {
                int[] ch = chunks.get(c);
                String title = it.title();
                if (chunks.size() > 1) {
                    title = title + " (part " + (c + 1) + " of " + chunks.size() + ")";
                }
                byDay.computeIfAbsent(ch[0], k -> new ArrayList<>()).add(new PlannedTask(
                        req.startDate().plusDays(ch[0]), it.type(), title, it.description(), it.topic().id(),
                        ch[1], 0));
            }
        }
        if (!skipped.isEmpty()) {
            String shown = skipped.size() > 6
                    ? String.join(", ", skipped.subList(0, 6)) + " and " + (skipped.size() - 6) + " more"
                    : String.join(", ", skipped);
            warnings.add("Not enough time for every topic. Skipped: " + shown
                    + ". Increase daily hours or choose fewer subjects to include them.");
        }

        // Assemble each work day: topic tasks, then revision, then mock interview.
        List<String> recentTopics = new ArrayList<>();
        for (int d = 0; d < workDays; d++) {
            LocalDate date = req.startDate().plusDays(d);
            List<PlannedTask> dayTasks = byDay.getOrDefault(d, List.of());
            for (PlannedTask t : dayTasks) {
                out.add(withOrder(t, ++order[d]));
                if (!recentTopics.contains(topicLabel(t)) && t.topicId() != null) {
                    recentTopics.add(topicLabel(t));
                }
            }
            if (revisionMinutesByDay.containsKey(d)) {
                int from = Math.max(0, recentTopics.size() - 6);
                String list = recentTopics.isEmpty() ? "your recent topics"
                        : String.join(", ", recentTopics.subList(from, recentTopics.size()));
                out.add(new PlannedTask(date, TaskType.REVISION, "Revision session",
                        "Revise what you studied recently: " + list + ". Re-read your notes and redo weak questions.",
                        null, revisionMinutesByDay.get(d), ++order[d]));
            }
            if (mockMinutesByDay.containsKey(d)) {
                out.add(new PlannedTask(date, TaskType.MOCK_INTERVIEW, "Mock interview session",
                        "Answer interview questions aloud against the clock, as in a real interview, then review your answers.",
                        null, mockMinutesByDay.get(d), ++order[d]));
            }
        }

        // Final revision on the last preparation day.
        List<String> allTopics = new ArrayList<>();
        for (TopicInfo t : topics) {
            allTopics.add(t.title());
        }
        String covered = allTopics.size() > 10 ? String.join(", ", allTopics.subList(0, 10)) + " and more"
                : String.join(", ", allTopics);
        int finalDayIdx = n - 1;
        out.add(new PlannedTask(req.startDate().plusDays(finalDayIdx), TaskType.FINAL_REVISION,
                "Final interview revision",
                "Quick review of key topics (" + (covered.isEmpty() ? "your selected subjects" : covered)
                        + "), your bookmarked and weak questions, your introduction and questions for the interviewer."
                        + " Prepare documents and logistics, then rest well.",
                null, finalMinutes, crashDay ? order[0] + 1 : 1));
        return new Result(out, warnings);
    }

    /**
     * Re-distributes pending tasks over the days from {@code from} to {@code lastDate} (inclusive), keeping their
     * order. {@code usedMinutes} holds minutes already committed (for example completed tasks today).
     * Tasks that cannot fit are placed on lastDate and a warning is returned.
     */
    public static RepackResult repack(List<RepackItem> items, LocalDate from, LocalDate lastDate, int dailyMinutes,
                                      Map<LocalDate, Integer> usedMinutes) {
        Map<Long, LocalDate> result = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        if (lastDate.isBefore(from)) {
            lastDate = from;
        }
        int daily = Math.max(15, dailyMinutes);
        LocalDate day = from;
        int used = usedMinutes.getOrDefault(day, 0);
        int overbooked = 0;
        for (RepackItem it : items) {
            while (used > 0 && used + it.minutes() > daily && day.isBefore(lastDate)) {
                day = day.plusDays(1);
                used = usedMinutes.getOrDefault(day, 0);
            }
            if (used + it.minutes() > daily && !day.isBefore(lastDate) && used > 0) {
                overbooked++;
            }
            result.put(it.taskId(), day);
            used += it.minutes();
            if (used >= daily && day.isBefore(lastDate)) {
                day = day.plusDays(1);
                used = usedMinutes.getOrDefault(day, 0);
            }
        }
        if (overbooked > 0) {
            warnings.add(overbooked + " task(s) did not fit before the deadline and were added to the last available day."
                    + " Consider increasing daily study time.");
        }
        return new RepackResult(result, warnings);
    }

    // ---------------------------------------------------------------- helpers

    private record Item(TopicInfo topic, TaskType type, String title, String description, int minutes) {
        Item withMinutes(int m) {
            return new Item(topic, type, title, description, m);
        }
    }

    private static List<Item> buildItems(List<TopicInfo> topics, Set<LearningMethod> methods, double levelFactor) {
        List<Item> items = new ArrayList<>();
        double totalWeight = 0;
        for (LearningMethod m : methods) {
            totalWeight += weight(m);
        }
        for (TopicInfo t : topics) {
            int base = roundUp5((int) Math.ceil(t.estimatedMinutes() * levelFactor));
            for (LearningMethod m : methods) {
                int minutes = Math.max(10, roundUp5((int) Math.ceil(base * weight(m) / totalWeight
                        * (methods.size() == 1 ? 1.0 : 1.0))));
                items.add(new Item(t, typeFor(m), titleFor(m, t), descriptionFor(m, t), minutes));
            }
        }
        return items;
    }

    private static double weight(LearningMethod m) {
        return switch (m) {
            case READING -> 0.35;
            case WATCHING -> 0.20;
            case CODING -> 0.30;
            case QUESTIONS -> 0.25;
            case QUIZ -> 0.15;
            case PRACTICAL -> 0.25;
            default -> 0.0;
        };
    }

    private static TaskType typeFor(LearningMethod m) {
        return switch (m) {
            case READING -> TaskType.STUDY;
            case WATCHING -> TaskType.WATCH;
            case CODING -> TaskType.CODING;
            case QUESTIONS -> TaskType.QUESTIONS;
            case QUIZ -> TaskType.QUIZ;
            case PRACTICAL -> TaskType.PRACTICAL;
            default -> TaskType.CUSTOM;
        };
    }

    private static String titleFor(LearningMethod m, TopicInfo t) {
        return switch (m) {
            case READING -> "Study: " + t.title();
            case WATCHING -> "Watch a tutorial: " + t.title();
            case CODING -> "Coding practice: " + t.title();
            case QUESTIONS -> "Practise interview questions: " + t.title();
            case QUIZ -> "Quiz yourself: " + t.title();
            case PRACTICAL -> "Practical exercise: " + t.title();
            default -> t.title();
        };
    }

    private static String descriptionFor(LearningMethod m, TopicInfo t) {
        String cat = t.categoryName();
        return switch (m) {
            case READING -> "Read the study notes for " + t.title() + " (" + cat + ") and write down key points.";
            case WATCHING -> "Watch a trusted tutorial or lecture about " + t.title() + " (" + cat + ") and take short notes.";
            case CODING -> "Write small programs or queries that apply " + t.title() + " (" + cat + ") from memory.";
            case QUESTIONS -> "Answer the interview questions for " + t.title() + " (" + cat + ") aloud, then check the answers.";
            case QUIZ -> "Test yourself on " + t.title() + " (" + cat + ") with a short quiz and review every wrong answer.";
            case PRACTICAL -> "Build or modify a small hands-on example that uses " + t.title() + " (" + cat + ").";
            default -> t.title();
        };
    }

    private static String topicLabel(PlannedTask t) {
        int idx = t.title().indexOf(": ");
        String label = idx >= 0 ? t.title().substring(idx + 2) : t.title();
        int part = label.indexOf(" (part ");
        return part >= 0 ? label.substring(0, part) : label;
    }

    private static PlannedTask withOrder(PlannedTask t, int order) {
        return new PlannedTask(t.date(), t.type(), t.title(), t.description(), t.topicId(), t.minutes(), order);
    }

    private static int roundDown5(int v) {
        return (v / 5) * 5;
    }

    private static int roundUp5(int v) {
        return ((v + 4) / 5) * 5;
    }
}
