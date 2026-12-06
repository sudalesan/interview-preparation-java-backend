package com.interviewplatform.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.dto.AuthDtos.ChangePasswordRequest;
import com.interviewplatform.dto.AuthDtos.DeleteAccountRequest;
import com.interviewplatform.dto.AuthDtos.ProfileRequest;
import com.interviewplatform.dto.AuthDtos.UserDto;
import com.interviewplatform.security.RefreshTokenCookies;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.UserService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/users/me")
public class UserController {

    private final UserService users;
    private final RefreshTokenCookies cookies;

    public UserController(UserService users, RefreshTokenCookies cookies) {
        this.users = users;
        this.cookies = cookies;
    }

    @GetMapping
    public UserDto me() {
        return users.getProfile(SecurityUtils.currentUserId());
    }

    @PutMapping
    public UserDto update(@Valid @RequestBody ProfileRequest request) {
        return users.updateProfile(SecurityUtils.currentUserId(), request);
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                               HttpServletResponse response) {
        users.changePassword(SecurityUtils.currentUserId(), request);
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> delete(@Valid @RequestBody DeleteAccountRequest request, HttpServletResponse response) {
        users.deleteAccount(SecurityUtils.currentUserId(), request.password());
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
        return ResponseEntity.noContent().build();
    }
}
