package com.interviewplatform.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.dto.LibraryDtos.CategoryDto;
import com.interviewplatform.dto.LibraryDtos.CategoryProgress;
import com.interviewplatform.dto.LibraryDtos.QuestionDto;
import com.interviewplatform.dto.LibraryDtos.QuestionProgressRequest;
import com.interviewplatform.dto.LibraryDtos.TopicDto;
import com.interviewplatform.dto.PageResponse;
import com.interviewplatform.entity.Bookmark;
import com.interviewplatform.entity.Difficulty;
import com.interviewplatform.entity.InterviewQuestion;
import com.interviewplatform.entity.LearningCategory;
import com.interviewplatform.entity.LearningTopic;
import com.interviewplatform.entity.QuestionProgress;
import com.interviewplatform.entity.QuestionType;
import com.interviewplatform.exception.ResourceNotFoundException;
import com.interviewplatform.repository.BookmarkRepository;
import com.interviewplatform.repository.InterviewQuestionRepository;
import com.interviewplatform.repository.LearningCategoryRepository;
import com.interviewplatform.repository.LearningTopicRepository;
import com.interviewplatform.repository.QuestionProgressRepository;

import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

@Service
public class LibraryService {

    private final LearningCategoryRepository categories;
    private final LearningTopicRepository topics;
    private final InterviewQuestionRepository questions;
    private final BookmarkRepository bookmarks;
    private final QuestionProgressRepository progress;

    public LibraryService(LearningCategoryRepository categories, LearningTopicRepository topics,
                          InterviewQuestionRepository questions, BookmarkRepository bookmarks,
                          QuestionProgressRepository progress) {
        this.categories = categories;
        this.topics = topics;
        this.questions = questions;
        this.bookmarks = bookmarks;
        this.progress = progress;
    }

    // ---------------------------------------------------------------- categories & topics

    @Transactional(readOnly = true)
    public List<CategoryDto> categories() {
        Map<Long, Long> topicCounts = countMap(topics.countByCategory());
        Map<Long, Long> questionCounts = countMap(questions.countByCategory());
        return categories.findAllByOrderBySortOrderAsc().stream()
                .map(c -> new CategoryDto(c.getId(), c.getName(), c.getSlug(), c.getDescription(),
                        topicCounts.getOrDefault(c.getId(), 0L), questionCounts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TopicDto> topicsOfCategory(Long categoryId) {
        LearningCategory category = categories.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));
        return topics.findByCategoryIdOrderBySortOrderAsc(categoryId).stream()
                .map(t -> toTopic(t, category.getName(), false)).toList();
    }

    @Transactional(readOnly = true)
    public TopicDto topic(Long id) {
        LearningTopic t = topics.findById(id).orElseThrow(() -> new ResourceNotFoundException("Topic not found."));
        String categoryName = categories.findById(t.getCategoryId()).map(LearningCategory::getName).orElse("");
        return toTopic(t, categoryName, true);
    }

    // ---------------------------------------------------------------- questions

    @Transactional(readOnly = true)
    public PageResponse<QuestionDto> searchQuestions(Long userId, String q, Long categoryId, Long topicId,
                                                     Difficulty difficulty, QuestionType type, Boolean completed,
                                                     int page, int size) {
        Specification<InterviewQuestion> spec = Specification.where(null);
        if (q != null && !q.isBlank()) {
            spec = spec.and(Specs.containsAny(q, "questionText"));
        }
        if (categoryId != null) {
            spec = spec.and(Specs.equal("categoryId", categoryId));
        }
        if (topicId != null) {
            spec = spec.and(Specs.equal("topicId", topicId));
        }
        if (difficulty != null) {
            spec = spec.and(Specs.equal("difficulty", difficulty));
        }
        if (type != null) {
            spec = spec.and(Specs.equal("questionType", type));
        }
        if (completed != null) {
            spec = spec.and(completedSpec(userId, completed));
        }
        Page<InterviewQuestion> result = questions.findAll(spec, pageable(page, size, Sort.by("id")));
        return toPage(userId, result, false);
    }

    @Transactional(readOnly = true)
    public QuestionDto question(Long userId, Long id) {
        InterviewQuestion q = questions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Question not found."));
        return enrich(userId, List.of(q), true).get(0);
    }

    @Transactional(readOnly = true)
    public PageResponse<QuestionDto> bookmarked(Long userId, int page, int size) {
        return toPage(userId, questions.findBookmarked(userId, pageable(page, size, Sort.unsorted())), false);
    }

    @Transactional(readOnly = true)
    public PageResponse<QuestionDto> weak(Long userId, int page, int size) {
        return toPage(userId, questions.findWeak(userId, pageable(page, size, Sort.unsorted())), false);
    }

    @Transactional
    public QuestionDto setBookmark(Long userId, Long questionId, boolean bookmarked) {
        InterviewQuestion q = questions.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found."));
        var existing = bookmarks.findByUserIdAndQuestionId(userId, questionId);
        if (bookmarked && existing.isEmpty()) {
            Bookmark b = new Bookmark();
            b.setUserId(userId);
            b.setQuestionId(questionId);
            try {
                bookmarks.saveAndFlush(b);
            } catch (DataIntegrityViolationException ignored) {
                // a parallel request already created it: the end state is the same
            }
        } else if (!bookmarked && existing.isPresent()) {
            bookmarks.delete(existing.get());
            bookmarks.flush();
        }
        return enrich(userId, List.of(q), true).get(0);
    }

    @Transactional
    public QuestionDto updateProgress(Long userId, Long questionId, QuestionProgressRequest r) {
        InterviewQuestion q = questions.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found."));
        QuestionProgress p = progress.findByUserIdAndQuestionId(userId, questionId).orElseGet(() -> {
            QuestionProgress np = new QuestionProgress();
            np.setUserId(userId);
            np.setQuestionId(questionId);
            return np;
        });
        if (r.completed() != null) {
            p.setCompleted(r.completed());
        }
        if (r.weak() != null) {
            p.setWeak(r.weak());
        }
        progress.saveAndFlush(p);
        return enrich(userId, List.of(q), true).get(0);
    }

    @Transactional(readOnly = true)
    public List<CategoryProgress> categoryProgress(Long userId) {
        Map<Long, Long> totals = countMap(questions.countByCategory());
        Map<Long, Long> done = countMap(progress.completedCountByCategory(userId));
        Map<Long, Long> weak = countMap(progress.weakCountByCategory(userId));
        return categories.findAllByOrderBySortOrderAsc().stream()
                .map(c -> new CategoryProgress(c.getId(), c.getName(), totals.getOrDefault(c.getId(), 0L),
                        done.getOrDefault(c.getId(), 0L), weak.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    // ---------------------------------------------------------------- helpers

    private Specification<InterviewQuestion> completedSpec(Long userId, boolean completed) {
        return (root, query, cb) -> {
            Subquery<Long> sub = query.subquery(Long.class);
            Root<QuestionProgress> p = sub.from(QuestionProgress.class);
            sub.select(p.<Long>get("questionId")).where(cb.equal(p.get("userId"), userId), cb.isTrue(p.<Boolean>get("completed")));
            return completed ? root.get("id").in(sub) : cb.not(root.get("id").in(sub));
        };
    }

    private static Pageable pageable(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50), sort);
    }

    private PageResponse<QuestionDto> toPage(Long userId, Page<InterviewQuestion> page, boolean withAnswers) {
        List<QuestionDto> dtos = enrich(userId, page.getContent(), withAnswers);
        return new PageResponse<>(dtos, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    /** Adds category/topic names and the user's bookmark/progress flags with three batched queries (no N+1). */
    private List<QuestionDto> enrich(Long userId, List<InterviewQuestion> list, boolean withAnswers) {
        if (list.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = list.stream().map(InterviewQuestion::getId).collect(Collectors.toSet());
        Set<Long> bookmarked = bookmarks.findByUserIdAndQuestionIdIn(userId, ids).stream()
                .map(Bookmark::getQuestionId).collect(Collectors.toSet());
        Map<Long, QuestionProgress> progressById = new HashMap<>();
        for (QuestionProgress p : progress.findByUserIdAndQuestionIdIn(userId, ids)) {
            progressById.put(p.getQuestionId(), p);
        }
        Map<Long, String> categoryNames = new HashMap<>();
        categories.findAllById(list.stream().map(InterviewQuestion::getCategoryId).collect(Collectors.toSet()))
                .forEach(c -> categoryNames.put(c.getId(), c.getName()));
        Set<Long> topicIds = new HashSet<>();
        list.forEach(q -> {
            if (q.getTopicId() != null) {
                topicIds.add(q.getTopicId());
            }
        });
        Map<Long, String> topicTitles = new HashMap<>();
        topics.findAllById(topicIds).forEach(t -> topicTitles.put(t.getId(), t.getTitle()));

        List<QuestionDto> out = new ArrayList<>();
        for (InterviewQuestion q : list) {
            QuestionProgress p = progressById.get(q.getId());
            out.add(new QuestionDto(q.getId(), q.getCategoryId(), categoryNames.getOrDefault(q.getCategoryId(), ""),
                    q.getTopicId(), q.getTopicId() == null ? null : topicTitles.get(q.getTopicId()),
                    q.getQuestionType(), q.getDifficulty(), q.getQuestionText(),
                    withAnswers ? q.getAnswerText() : null, withAnswers ? q.getExplanation() : null,
                    bookmarked.contains(q.getId()), p != null && p.isCompleted(), p != null && p.isWeak()));
        }
        return out;
    }

    private static TopicDto toTopic(LearningTopic t, String categoryName, boolean withContent) {
        return new TopicDto(t.getId(), t.getCategoryId(), categoryName, t.getTitle(), t.getSummary(),
                withContent ? t.getContent() : null, t.getDifficulty(), t.getEstimatedMinutes());
    }

    private static Map<Long, Long> countMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] r : rows) {
            map.put((Long) r[0], ((Number) r[1]).longValue());
        }
        return map;
    }
}
