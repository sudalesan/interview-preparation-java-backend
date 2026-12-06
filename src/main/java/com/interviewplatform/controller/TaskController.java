package com.interviewplatform.controller;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.dto.PlanDtos.TaskDto;
import com.interviewplatform.dto.PlanDtos.TaskRequest;
import com.interviewplatform.dto.PlanDtos.TaskStatusRequest;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.StudyPlanService;

import jakarta.validation.Valid;

/** The daily study tracker: tasks of one day, a date range, missed tasks, completion and editing. */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final StudyPlanService plans;
    private final Clock clock;

    public TaskController(StudyPlanService plans, Clock clock) {
        this.plans = plans;
        this.clock = clock;
    }

    @GetMapping
    public List<TaskDto> forDate(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return plans.tasksForDate(SecurityUtils.currentUserId(), date == null ? LocalDate.now(clock) : date);
    }

    @GetMapping("/range")
    public List<TaskDto> range(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return plans.tasksBetween(SecurityUtils.currentUserId(), from, to);
    }

    @GetMapping("/missed")
    public List<TaskDto> missed() {
        return plans.missedTasks(SecurityUtils.currentUserId());
    }

    @PatchMapping("/{id}/status")
    public TaskDto setStatus(@PathVariable Long id, @RequestBody TaskStatusRequest request) {
        return plans.setTaskCompleted(SecurityUtils.currentUserId(), id, request.completed());
    }

    @PutMapping("/{id}")
    public TaskDto update(@PathVariable Long id, @Valid @RequestBody TaskRequest request) {
        return plans.updateTask(SecurityUtils.currentUserId(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        plans.deleteTask(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
