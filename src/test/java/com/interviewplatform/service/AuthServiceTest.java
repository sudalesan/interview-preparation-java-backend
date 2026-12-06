package com.interviewplatform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.interviewplatform.TestProps;
import com.interviewplatform.dto.AuthDtos.LoginRequest;
import com.interviewplatform.dto.AuthDtos.RegisterRequest;
import com.interviewplatform.dto.AuthDtos.UserDto;
import com.interviewplatform.entity.SkillLevel;
import com.interviewplatform.entity.User;
import com.interviewplatform.exception.ConflictException;
import com.interviewplatform.exception.UnauthorizedException;
import com.interviewplatform.repository.PasswordResetTokenRepository;
import com.interviewplatform.repository.RoleRepository;
import com.interviewplatform.repository.UserRepository;
import com.interviewplatform.security.JwtService;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository users;
    @Mock private RoleRepository roles;
    @Mock private PasswordResetTokenRepository resetTokens;
    @Mock private PasswordEncoder encoder;
    @Mock private RefreshTokenService refreshTokens;
    @Mock private EmailSender email;
    @Mock private UserService userService;
    @Mock private NotificationService notifications;

    private AuthService service;
    private final JwtService jwt = new JwtService(TestProps.props());

    @BeforeEach
    void setUp() {
        lenient().when(encoder.encode(anyString())).thenReturn("encoded");
        service = new AuthService(users, roles, resetTokens, encoder, jwt, refreshTokens, email, userService,
                notifications, TestProps.props());
    }

    private User user(int failed, Instant lockedUntil) {
        User u = new User();
        u.setEmail("a@example.com");
        u.setPasswordHash("hash");
        u.setFailedLoginAttempts(failed);
        u.setLockedUntil(lockedUntil);
        return u;
    }

    private static LoginRequest login(String password) {
        return new LoginRequest("a@example.com", password);
    }

    @Test
    void unknownEmailGetsTheGenericMessageAndNoTokens() {
        when(users.findByEmail("a@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.login(login("whatever"), "1.1.1.1", "ua"))
                .isInstanceOf(UnauthorizedException.class).hasMessageContaining("Invalid email or password");
        verify(refreshTokens, never()).issueNewFamily(any(), any(), any());
    }

    @Test
    void wrongPasswordCountsAsAFailedAttempt() {
        User u = user(0, null);
        when(users.findByEmail("a@example.com")).thenReturn(Optional.of(u));
        when(encoder.matches("bad", "hash")).thenReturn(false);
        assertThatThrownBy(() -> service.login(login("bad"), "1.1.1.1", "ua")).isInstanceOf(UnauthorizedException.class);
        assertThat(u.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(u.getLockedUntil()).isNull();
        verify(users).save(u);
    }

    @Test
    void fifthFailedAttemptLocksTheAccount() {
        User u = user(4, null);
        when(users.findByEmail("a@example.com")).thenReturn(Optional.of(u));
        when(encoder.matches("bad", "hash")).thenReturn(false);
        assertThatThrownBy(() -> service.login(login("bad"), "1.1.1.1", "ua")).isInstanceOf(UnauthorizedException.class);
        assertThat(u.getLockedUntil()).isAfter(Instant.now());
        assertThat(u.getFailedLoginAttempts()).isZero();
    }

    @Test
    void lockedAccountCannotLogInEvenWithTheRightPassword() {
        User u = user(0, Instant.now().plusSeconds(600));
        when(users.findByEmail("a@example.com")).thenReturn(Optional.of(u));
        assertThatThrownBy(() -> service.login(login("right"), "1.1.1.1", "ua")).isInstanceOf(UnauthorizedException.class);
        verify(encoder, never()).matches("right", "hash");
        verify(refreshTokens, never()).issueNewFamily(any(), any(), any());
    }

    @Test
    void successfulLoginResetsCountersAndReturnsTokens() {
        User u = user(3, null);
        when(users.findByEmail("a@example.com")).thenReturn(Optional.of(u));
        when(encoder.matches("right", "hash")).thenReturn(true);
        when(refreshTokens.issueNewFamily(any(), eq("1.1.1.1"), eq("ua"))).thenReturn("refresh-raw");
        when(refreshTokens.refreshSeconds()).thenReturn(3600L);
        when(userService.toDto(u)).thenReturn(new UserDto(1L, "a@example.com", "A", List.of("USER"), null, null, null,
                null, null, SkillLevel.BEGINNER, 120, List.of(), null));

        AuthService.LoginResult result = service.login(login("right"), "1.1.1.1", "ua");

        assertThat(result.refreshToken()).isEqualTo("refresh-raw");
        assertThat(result.response().accessToken()).isNotBlank();
        assertThat(u.getFailedLoginAttempts()).isZero();
        assertThat(u.getLastLoginAt()).isNotNull();
    }

    @Test
    void emailIsNormalisedBeforeLookup() {
        when(users.findByEmail("a@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.login(new LoginRequest("  A@Example.COM ", "x"), "ip", "ua"))
                .isInstanceOf(UnauthorizedException.class);
        verify(users).findByEmail("a@example.com");
    }

    @Test
    void forgotPasswordForAnUnknownEmailSendsNothingAndDoesNotFail() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());
        service.forgotPassword("nobody@example.com");
        verify(email, never()).sendPasswordReset(any(), any());
    }

    @Test
    void registeringAnExistingEmailIsAConflict() {
        when(users.existsByEmail("a@example.com")).thenReturn(true);
        assertThatThrownBy(() -> service.register(new RegisterRequest("A", "A@example.com", "Str0ng!Passw0rd")))
                .isInstanceOf(ConflictException.class);
        verify(users, never()).saveAndFlush(any());
    }
}
