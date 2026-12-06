package com.interviewplatform.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.dto.LibraryDtos.CategoryDto;
import com.interviewplatform.dto.LibraryDtos.QuestionDto;
import com.interviewplatform.dto.LibraryDtos.QuestionProgressRequest;
import com.interviewplatform.dto.LibraryDtos.TopicDto;
import com.interviewplatform.dto.PageResponse;
import com.interviewplatform.entity.Difficulty;
import com.interviewplatform.entity.QuestionType;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.LibraryService;

@RestController
@RequestMapping("/api/library")
public class LibraryController {

    private final LibraryService library;

    public LibraryController(LibraryService library) {
        this.library = library;
    }

    @GetMapping("/categories")
    public List<CategoryDto> categories() {
        return library.categories();
    }

    @GetMapping("/categories/{id}/topics")
    public List<TopicDto> topics(@PathVariable Long id) {
        return library.topicsOfCategory(id);
    }

    @GetMapping("/topics/{id}")
    public TopicDto topic(@PathVariable Long id) {
        return library.topic(id);
    }

    @GetMapping("/questions")
    public PageResponse<QuestionDto> questions(@RequestParam(required = false) String q,
                                               @RequestParam(required = false) Long categoryId,
                                               @RequestParam(required = false) Long topicId,
                                               @RequestParam(required = false) Difficulty difficulty,
                                               @RequestParam(required = false) QuestionType type,
                                               @RequestParam(required = false) Boolean completed,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "10") int size) {
        return library.searchQuestions(SecurityUtils.currentUserId(), q, categoryId, topicId, difficulty, type,
                completed, page, size);
    }

    @GetMapping("/questions/{id}")
    public QuestionDto question(@PathVariable Long id) {
        return library.question(SecurityUtils.currentUserId(), id);
    }

    @PutMapping("/questions/{id}/bookmark")
    public QuestionDto bookmark(@PathVariable Long id) {
        return library.setBookmark(SecurityUtils.currentUserId(), id, true);
    }

    @DeleteMapping("/questions/{id}/bookmark")
    public QuestionDto removeBookmark(@PathVariable Long id) {
        return library.setBookmark(SecurityUtils.currentUserId(), id, false);
    }

    @PutMapping("/questions/{id}/progress")
    public QuestionDto progress(@PathVariable Long id, @RequestBody QuestionProgressRequest request) {
        return library.updateProgress(SecurityUtils.currentUserId(), id, request);
    }

    @GetMapping("/bookmarks")
    public PageResponse<QuestionDto> bookmarks(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "10") int size) {
        return library.bookmarked(SecurityUtils.currentUserId(), page, size);
    }

    @GetMapping("/weak")
    public PageResponse<QuestionDto> weak(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "10") int size) {
        return library.weak(SecurityUtils.currentUserId(), page, size);
    }
}
