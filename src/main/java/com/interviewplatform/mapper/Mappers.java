package com.interviewplatform.mapper;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.interviewplatform.dto.AuthDtos.UserDto;
import com.interviewplatform.dto.InterviewDtos.InterviewResponse;
import com.interviewplatform.dto.NotificationDtos.NotificationDto;
import com.interviewplatform.dto.PlanDtos.TaskDto;
import com.interviewplatform.dto.ResumeDto;
import com.interviewplatform.entity.Interview;
import com.interviewplatform.entity.LearningMethod;
import com.interviewplatform.entity.Notification;
import com.interviewplatform.entity.Resume;
import com.interviewplatform.entity.Role;
import com.interviewplatform.entity.StudyPlanTask;
import com.interviewplatform.entity.TaskStatus;
import com.interviewplatform.entity.User;

/** Entity to DTO conversion. Password hashes and internal fields are never copied into DTOs. */
public final class Mappers {

    private Mappers() {
    }

    public static UserDto toUserDto(User u, List<LearningMethod> methods) {
        List<String> roles = u.getRoles().stream().map(Role::getName).map(Enum::name).sorted().toList();
        return new UserDto(u.getId(), u.getEmail(), u.getFullName(), roles, u.getCollege(), u.getEducation(),
                u.getGraduationYear(), u.getTechnicalSkills(), u.getCareerInterests(), u.getSkillLevel(),
                u.getDefaultStudyMinutes(), methods, u.getCreatedAt());
    }

    public static InterviewResponse toInterviewResponse(Interview i, LocalDate today) {
        long daysLeft = ChronoUnit.DAYS.between(today, i.getInterviewAt().toLocalDate());
        return new InterviewResponse(i.getId(), i.getCompanyName(), i.getJobRole(), i.getInterviewAt(), i.getType(),
                i.getLocation(), i.getMeetingLink(), i.getNotes(), i.getStatus(), daysLeft, i.getCreatedAt());
    }

    public static TaskDto toTaskDto(StudyPlanTask t, LocalDate today) {
        boolean missed = t.getStatus() == TaskStatus.PENDING && t.getTaskDate().isBefore(today);
        return new TaskDto(t.getId(), t.getPlanId(), t.getTaskDate(), t.getTaskType(), t.getTitle(), t.getDescription(),
                t.getTopicId(), t.getDurationMinutes(), t.getSortOrder(), t.getStatus(), t.getCompletedAt(), missed);
    }

    public static NotificationDto toNotificationDto(Notification n) {
        return new NotificationDto(n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.isReadFlag(), n.getCreatedAt());
    }

    public static ResumeDto toResumeDto(Resume r) {
        return new ResumeDto(r.getOriginalFilename(), r.getFileSize(), r.getContentType(), r.getUpdatedAt());
    }
}
