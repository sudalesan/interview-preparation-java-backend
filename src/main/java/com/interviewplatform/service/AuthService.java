package com.interviewplatform.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.config.AppProperties;
import com.interviewplatform.dto.AuthDtos.AuthResponse;
import com.interviewplatform.dto.AuthDtos.LoginRequest;
import com.interviewplatform.dto.AuthDtos.RegisterRequest;
import com.interviewplatform.dto.AuthDtos.ResetPasswordRequest;
import com.interviewplatform.dto.AuthDtos.UserDto;
import com.interviewplatform.entity.NotificationType;
import com.interviewplatform.entity.PasswordResetToken;
import com.interviewplatform.entity.Role;
import com.interviewplatform.entity.RoleName;
import com.interviewplatform.entity.User;
import com.interviewplatform.exception.BadRequestException;
import com.interviewplatform.exception.ConflictException;
import com.interviewplatform.exception.UnauthorizedException;
import com.interviewplatform.repository.PasswordResetTokenRepository;
import com.interviewplatform.repository.RoleRepository;
import com.interviewplatform.repository.UserRepository;
import com.interviewplatform.security.JwtService;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final Duration RESET_TOKEN_TTL = Duration.ofHours(1);
    private static final String INVALID_CREDENTIALS = "Invalid email or password, or the account is temporarily locked.";

    /** The controller turns this into a JSON body plus the HttpOnly refresh cookie. */
    public record LoginResult(AuthResponse response, String refreshToken, long refreshSeconds) {
    }

    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final RefreshTokenService refreshTokens;
    private final EmailSender email;
    private final UserService userService;
    private final NotificationService notifications;
    private final AppProperties props;
    /** Used to spend the same time on unknown emails as on wrong passwords (prevents timing based user discovery). */
    private final String dummyHash;

    public AuthService(UserRepository users, RoleRepository roles, PasswordResetTokenRepository resetTokens,
                       PasswordEncoder encoder, JwtService jwt, RefreshTokenService refreshTokens, EmailSender email,
                       UserService userService, NotificationService notifications, AppProperties props) {
        this.users = users;
        this.roles = roles;
        this.resetTokens = resetTokens;
        this.encoder = encoder;
        this.jwt = jwt;
        this.refreshTokens = refreshTokens;
        this.email = email;
        this.userService = userService;
        this.notifications = notifications;
        this.props = props;
        this.dummyHash = encoder.encode("not-a-real-password-" + System.nanoTime());
    }

    @Transactional
    public UserDto register(RegisterRequest r) {
        String mail = normalize(r.email());
        if (users.existsByEmail(mail)) {
            throw new ConflictException("An account with this email already exists.");
        }
        User user = new User();
        user.setEmail(mail);
        user.setFullName(r.fullName().trim());
        user.setPasswordHash(encoder.encode(r.password()));
        Role userRole = roles.findByName(RoleName.USER)
                .orElseThrow(() -> new IllegalStateException("Role USER is missing; run the database migrations."));
        user.getRoles().add(userRole);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("An account with this email already exists.");
        }
        notifications.createIfAbsent(user.getId(), NotificationType.SYSTEM, "Welcome to Interview Prep",
                "Add your upcoming interview, then generate a personalised study plan to get started.", "welcome");
        return userService.toDto(user);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public LoginResult login(LoginRequest r, String ip, String userAgent) {
        Instant now = Instant.now();
        User user = users.findByEmail(normalize(r.email())).orElse(null);
        if (user == null) {
            encoder.matches(r.password(), dummyHash);
            throw new UnauthorizedException(INVALID_CREDENTIALS);
        }
        boolean locked = user.getLockedUntil() != null && user.getLockedUntil().isAfter(now);
        if (!user.isEnabled() || locked) {
            encoder.matches(r.password(), dummyHash);
            throw new UnauthorizedException(INVALID_CREDENTIALS);
        }
        if (!encoder.matches(r.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setLockedUntil(now.plus(LOCK_DURATION));
                user.setFailedLoginAttempts(0);
                log.warn("Account {} locked for {} minutes after repeated failed logins", user.getId(),
                        LOCK_DURATION.toMinutes());
            } else {
                user.setFailedLoginAttempts(attempts);
            }
            users.save(user);
            throw new UnauthorizedException(INVALID_CREDENTIALS);
        }
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        users.save(user);
        return issue(user, refreshTokens.issueNewFamily(user.getId(), ip, userAgent));
    }

    /** Rotates the refresh token and returns a new access token. */
    public LoginResult refresh(String rawRefreshToken, String ip, String userAgent) {
        RefreshTokenService.Issued issued = refreshTokens.rotate(rawRefreshToken, ip, userAgent);
        return issue(issued.user(), issued.rawToken());
    }

    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null) {
            refreshTokens.revokeFamilyOf(rawRefreshToken);
        }
    }

    public void logoutAllDevices(Long userId) {
        refreshTokens.revokeAllForUser(userId);
    }

    /** Always completes silently, so the response never reveals whether an account exists. */
    @Transactional
    public void forgotPassword(String emailAddress) {
        users.findByEmail(normalize(emailAddress)).filter(User::isEnabled).ifPresent(user -> {
            resetTokens.invalidateAllForUser(user.getId(), Instant.now());
            String raw = TokenHasher.newToken();
            PasswordResetToken t = new PasswordResetToken();
            t.setUserId(user.getId());
            t.setTokenHash(TokenHasher.sha256Hex(raw));
            t.setExpiresAt(Instant.now().plus(RESET_TOKEN_TTL));
            resetTokens.save(t);
            email.sendPasswordReset(user.getEmail(), props.frontendUrl() + "/reset-password?token=" + raw);
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest r) {
        Instant now = Instant.now();
        PasswordResetToken token = resetTokens.findByTokenHash(TokenHasher.sha256Hex(r.token()))
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new BadRequestException("This reset link is invalid or has expired."));
        User user = users.findById(token.getUserId())
                .orElseThrow(() -> new BadRequestException("This reset link is invalid or has expired."));
        user.setPasswordHash(encoder.encode(r.newPassword()));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        users.save(user);
        token.setUsedAt(now);
        resetTokens.save(token);
        resetTokens.invalidateAllForUser(user.getId(), now);
        refreshTokens.revokeAllForUser(user.getId());
        notifications.createIfAbsent(user.getId(), NotificationType.SECURITY, "Password reset",
                "Your password was reset and you were signed out of all devices.",
                "pwd-reset-" + System.currentTimeMillis());
    }

    private LoginResult issue(User user, String rawRefreshToken) {
        List<String> roleNames = user.getRoles().stream().map(r -> r.getName().name()).sorted().toList();
        String access = jwt.createAccessToken(user.getId(), user.getEmail(), roleNames);
        AuthResponse response = new AuthResponse(access, jwt.accessTokenSeconds(), userService.toDto(user));
        return new LoginResult(response, rawRefreshToken, refreshTokens.refreshSeconds());
    }

    static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
