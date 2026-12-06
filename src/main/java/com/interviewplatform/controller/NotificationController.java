package com.interviewplatform.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interviewplatform.dto.NotificationDtos.NotificationDto;
import com.interviewplatform.dto.NotificationDtos.UnreadCount;
import com.interviewplatform.dto.PageResponse;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.NotificationService;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public PageResponse<NotificationDto> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        Long userId = SecurityUtils.currentUserId();
        notifications.generateFor(userId);
        return notifications.list(userId, unreadOnly, page, size);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount() {
        return new UnreadCount(notifications.unreadCount(SecurityUtils.currentUserId()));
    }

    @PostMapping("/{id}/read")
    public NotificationDto markRead(@PathVariable Long id) {
        return notifications.setRead(SecurityUtils.currentUserId(), id, true);
    }

    @PostMapping("/{id}/unread")
    public NotificationDto markUnread(@PathVariable Long id) {
        return notifications.setRead(SecurityUtils.currentUserId(), id, false);
    }

    @PostMapping("/read-all")
    public ResponseEntity<Void> markAllRead() {
        notifications.markAllRead(SecurityUtils.currentUserId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        notifications.delete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
