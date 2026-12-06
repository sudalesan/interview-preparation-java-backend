package com.interviewplatform.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.dto.PlanDtos.GeneratePlanRequest;
import com.interviewplatform.dto.PlanDtos.PlanDetail;
import com.interviewplatform.dto.PlanDtos.PlanSummary;
import com.interviewplatform.dto.PlanDtos.TaskDto;
import com.interviewplatform.dto.PlanDtos.TaskRequest;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.StudyPlanService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/study-plans")
public class StudyPlanController {

    private final StudyPlanService plans;

    public StudyPlanController(StudyPlanService plans) {
        this.plans = plans;
    }

    @GetMapping
    public List<PlanSummary> list() {
        return plans.list(SecurityUtils.currentUserId());
    }

    @PostMapping
    public ResponseEntity<PlanDetail> generate(@Valid @RequestBody GeneratePlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(plans.generate(SecurityUtils.currentUserId(), request));
    }

    @GetMapping("/{id}")
    public PlanDetail get(@PathVariable Long id) {
        return plans.get(SecurityUtils.currentUserId(), id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        plans.delete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/regenerate")
    public PlanDetail regenerate(@PathVariable Long id) {
        return plans.regenerate(SecurityUtils.currentUserId(), id);
    }

    @PostMapping("/{id}/reschedule")
    public PlanDetail reschedule(@PathVariable Long id) {
        return plans.reschedule(SecurityUtils.currentUserId(), id);
    }

    @PostMapping("/{id}/tasks")
    public ResponseEntity<TaskDto> addTask(@PathVariable Long id, @Valid @RequestBody TaskRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(plans.addTask(SecurityUtils.currentUserId(), id, request));
    }
}
