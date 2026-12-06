package com.interviewplatform.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.dto.AuthDtos.AuthResponse;
import com.interviewplatform.dto.AuthDtos.ForgotPasswordRequest;
import com.interviewplatform.dto.AuthDtos.LoginRequest;
import com.interviewplatform.dto.AuthDtos.MessageResponse;
import com.interviewplatform.dto.AuthDtos.RegisterRequest;
import com.interviewplatform.dto.AuthDtos.ResetPasswordRequest;
import com.interviewplatform.dto.AuthDtos.UserDto;
import com.interviewplatform.exception.UnauthorizedException;
import com.interviewplatform.security.RefreshTokenCookies;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.AuthService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final RefreshTokenCookies cookies;

    public AuthController(AuthService auth, RefreshTokenCookies cookies) {
        this.auth = auth;
        this.cookies = cookies;
    }

    @PostMapping("/register")
    public ResponseEntity<UserDto> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(auth.register(request));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http,
                              HttpServletResponse response) {
        AuthService.LoginResult result = auth.login(request, http.getRemoteAddr(), http.getHeader("User-Agent"));
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.create(result.refreshToken(), result.refreshSeconds()).toString());
        return result.response();
    }

    /** Needs the HttpOnly refresh cookie and the X-Requested-With header (enforced by CsrfHeaderFilter). */
    @PostMapping("/refresh")
    public AuthResponse refresh(HttpServletRequest http, HttpServletResponse response) {
        String raw = cookies.read(http).orElseThrow(() -> new UnauthorizedException("Session expired. Please sign in again."));
        try {
            AuthService.LoginResult result = auth.refresh(raw, http.getRemoteAddr(), http.getHeader("User-Agent"));
            response.addHeader(HttpHeaders.SET_COOKIE, cookies.create(result.refreshToken(), result.refreshSeconds()).toString());
            return result.response();
        } catch (UnauthorizedException ex) {
            response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest http, HttpServletResponse response) {
        cookies.read(http).ifPresent(auth::logout);
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(HttpServletResponse response) {
        auth.logoutAllDevices(SecurityUtils.currentUserId());
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
        return ResponseEntity.noContent().build();
    }

    /** Always answers 202 with the same text, whether or not the email belongs to an account. */
    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        auth.forgotPassword(request.email());
        return ResponseEntity.accepted().body(new MessageResponse(
                "If an account exists for that email, a password reset link has been sent."));
    }

    @PostMapping("/reset-password")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        auth.resetPassword(request);
        return new MessageResponse("Your password has been reset. You can now sign in.");
    }
}
