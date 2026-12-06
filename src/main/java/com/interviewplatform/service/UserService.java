package com.interviewplatform.service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.dto.AuthDtos.ChangePasswordRequest;
import com.interviewplatform.dto.AuthDtos.ProfileRequest;
import com.interviewplatform.dto.AuthDtos.UserDto;
import com.interviewplatform.entity.LearningMethod;
import com.interviewplatform.entity.LearningPreference;
import com.interviewplatform.entity.NotificationType;
import com.interviewplatform.entity.User;
import com.interviewplatform.exception.BadRequestException;
import com.interviewplatform.exception.ResourceNotFoundException;
import com.interviewplatform.mapper.Mappers;
import com.interviewplatform.repository.LearningPreferenceRepository;
import com.interviewplatform.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository users;
    private final LearningPreferenceRepository preferences;
    private final PasswordEncoder encoder;
    private final RefreshTokenService refreshTokens;
    private final NotificationService notifications;
    private final ResumeService resumes;

    public UserService(UserRepository users, LearningPreferenceRepository preferences, PasswordEncoder encoder,
                       RefreshTokenService refreshTokens, NotificationService notifications, ResumeService resumes) {
        this.users = users;
        this.preferences = preferences;
        this.encoder = encoder;
        this.refreshTokens = refreshTokens;
        this.notifications = notifications;
        this.resumes = resumes;
    }

    @Transactional(readOnly = true)
    public UserDto getProfile(Long userId) {
        return toDto(find(userId));
    }

    public UserDto toDto(User user) {
        List<LearningMethod> methods = preferences.findByUserId(user.getId()).stream()
                .map(LearningPreference::getMethod).sorted(Comparator.naturalOrder()).toList();
        return Mappers.toUserDto(user, methods);
    }

    @Transactional
    public UserDto updateProfile(Long userId, ProfileRequest r) {
        User user = find(userId);
        user.setFullName(r.fullName().trim());
        user.setCollege(blankToNull(r.college()));
        user.setEducation(blankToNull(r.education()));
        user.setGraduationYear(r.graduationYear());
        user.setTechnicalSkills(blankToNull(r.technicalSkills()));
        user.setCareerInterests(blankToNull(r.careerInterests()));
        user.setSkillLevel(r.skillLevel());
        user.setDefaultStudyMinutes(r.defaultStudyMinutes());
        users.save(user);
        if (r.learningMethods() != null) {
            preferences.deleteByUserId(userId);
            preferences.flush();
            Set<LearningMethod> methods = r.learningMethods();
            for (LearningMethod m : methods) {
                LearningPreference p = new LearningPreference();
                p.setUserId(userId);
                p.setMethod(m);
                preferences.save(p);
            }
        }
        return toDto(user);
    }

    /** Verifies the current password, stores the new hash and signs the user out of every device. */
    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest r) {
        User user = find(userId);
        if (!encoder.matches(r.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("The current password is incorrect.");
        }
        if (encoder.matches(r.newPassword(), user.getPasswordHash())) {
            throw new BadRequestException("The new password must be different from the current password.");
        }
        user.setPasswordHash(encoder.encode(r.newPassword()));
        users.save(user);
        refreshTokens.revokeAllForUser(userId);
        notifications.createIfAbsent(userId, NotificationType.SECURITY, "Password changed",
                "Your password was changed and you were signed out of all devices. If this was not you, reset your password immediately.",
                "pwd-change-" + System.currentTimeMillis());
    }

    @Transactional
    public void deleteAccount(Long userId, String password) {
        User user = find(userId);
        if (!encoder.matches(password, user.getPasswordHash())) {
            throw new BadRequestException("The password is incorrect.");
        }
        resumes.deleteStoredFileFor(userId);
        users.delete(user);   // every user-owned table is removed by ON DELETE CASCADE
    }

    public User find(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
