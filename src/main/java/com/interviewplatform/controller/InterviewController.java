package com.interviewplatform.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.dto.InterviewDtos.InterviewRequest;
import com.interviewplatform.dto.InterviewDtos.InterviewResponse;
import com.interviewplatform.dto.PageResponse;
import com.interviewplatform.entity.InterviewStatus;
import com.interviewplatform.entity.InterviewType;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.InterviewService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

    private final InterviewService interviews;

    public InterviewController(InterviewService interviews) {
        this.interviews = interviews;
    }

    @GetMapping
    public PageResponse<InterviewResponse> search(@RequestParam(required = false) String q,
                                                  @RequestParam(required = false) InterviewStatus status,
                                                  @RequestParam(required = false) InterviewType type,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "10") int size,
                                                  @RequestParam(defaultValue = "interviewAt") String sort,
                                                  @RequestParam(defaultValue = "asc") String dir) {
        return interviews.search(SecurityUtils.currentUserId(), q, status, type, page, size, sort, dir);
    }

    @PostMapping
    public ResponseEntity<InterviewResponse> create(@Valid @RequestBody InterviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(interviews.create(SecurityUtils.currentUserId(), request));
    }

    @GetMapping("/{id}")
    public InterviewResponse get(@PathVariable Long id) {
        return interviews.get(SecurityUtils.currentUserId(), id);
    }

    @PutMapping("/{id}")
    public InterviewResponse update(@PathVariable Long id, @Valid @RequestBody InterviewRequest request) {
        return interviews.update(SecurityUtils.currentUserId(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        interviews.delete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
