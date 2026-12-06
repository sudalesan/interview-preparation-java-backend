package com.interviewplatform.controller;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.repository.InterviewRepository;
import com.interviewplatform.repository.StudyPlanRepository;
import com.interviewplatform.repository.UserRepository;

/** Role based access example: enforced on the server both by URL rule and by method security. */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final UserRepository users;
    private final InterviewRepository interviews;
    private final StudyPlanRepository plans;

    public AdminController(UserRepository users, InterviewRepository interviews, StudyPlanRepository plans) {
        this.users = users;
        this.interviews = interviews;
        this.plans = plans;
    }

    @GetMapping("/stats")
    public Map<String, Long> stats() {
        return Map.of("users", users.count(), "interviews", interviews.count(), "studyPlans", plans.count());
    }
}
