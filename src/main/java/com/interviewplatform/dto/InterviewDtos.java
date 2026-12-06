package com.interviewplatform.dto;

import java.time.Instant;
import java.time.LocalDateTime;

import com.interviewplatform.entity.InterviewStatus;
import com.interviewplatform.entity.InterviewType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class InterviewDtos {

    private InterviewDtos() {
    }

    public record InterviewRequest(
            @NotBlank(message = "Company name is required") @Size(max = 160) String companyName,
            @NotBlank(message = "Job role is required") @Size(max = 160) String jobRole,
            @NotNull(message = "Interview date and time are required") LocalDateTime interviewAt,
            @NotNull(message = "Interview type is required") InterviewType type,
            @Size(max = 255) String location,
            @Size(max = 500) @Pattern(regexp = "^$|^https?://\\S+$", message = "Meeting link must start with http:// or https://") String meetingLink,
            @Size(max = 5000) String notes,
            InterviewStatus status) {
    }

    public record InterviewResponse(Long id, String companyName, String jobRole, LocalDateTime interviewAt,
                                    InterviewType type, String location, String meetingLink, String notes,
                                    InterviewStatus status, long daysLeft, Instant createdAt) {
    }
}
