package com.interviewplatform.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.dto.DashboardDtos.Dashboard;
import com.interviewplatform.dto.DashboardDtos.ProgressOverview;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.DashboardService;
import com.interviewplatform.service.ProgressService;

@RestController
@RequestMapping("/api")
public class DashboardController {

    private final DashboardService dashboard;
    private final ProgressService progress;

    public DashboardController(DashboardService dashboard, ProgressService progress) {
        this.dashboard = dashboard;
        this.progress = progress;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard() {
        return dashboard.build(SecurityUtils.currentUserId());
    }

    @GetMapping("/progress")
    public ProgressOverview progress() {
        return progress.overview(SecurityUtils.currentUserId());
    }
}
