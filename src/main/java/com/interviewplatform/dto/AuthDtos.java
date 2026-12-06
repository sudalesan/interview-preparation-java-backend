package com.interviewplatform.dto;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.interviewplatform.entity.LearningMethod;
import com.interviewplatform.entity.SkillLevel;
import com.interviewplatform.validation.StrongPassword;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Full name is required") @Size(max = 120) String fullName,
            @NotBlank(message = "Email is required") @Email(message = "Enter a valid email address") @Size(max = 254) String email,
            @StrongPassword String password) {
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required") @Email(message = "Enter a valid email address") String email,
            @NotBlank(message = "Password is required") @Size(max = 200) String password) {
    }

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required") @Email(message = "Enter a valid email address") String email) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "Token is required") @Size(max = 200) String token,
            @StrongPassword String newPassword) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required") @Size(max = 200) String currentPassword,
            @StrongPassword String newPassword) {
    }

    public record DeleteAccountRequest(@NotBlank(message = "Password is required") @Size(max = 200) String password) {
    }

    public record ProfileRequest(
            @NotBlank(message = "Full name is required") @Size(max = 120) String fullName,
            @Size(max = 160) String college,
            @Size(max = 160) String education,
            @Min(1980) @Max(2100) Integer graduationYear,
            @Size(max = 500) String technicalSkills,
            @Size(max = 500) String careerInterests,
            @NotNull(message = "Skill level is required") SkillLevel skillLevel,
            @Min(15) @Max(720) int defaultStudyMinutes,
            Set<LearningMethod> learningMethods) {
    }

    public record UserDto(Long id, String email, String fullName, List<String> roles, String college,
                          String education, Integer graduationYear, String technicalSkills, String careerInterests,
                          SkillLevel skillLevel, int defaultStudyMinutes, List<LearningMethod> learningMethods,
                          Instant createdAt) {
    }

    public record AuthResponse(String accessToken, long expiresInSeconds, UserDto user) {
    }

    public record MessageResponse(String message) {
    }
}
