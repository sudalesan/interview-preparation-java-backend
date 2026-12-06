package com.interviewplatform.dto;

import java.time.Instant;

import com.interviewplatform.entity.NotificationType;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationDto(Long id, NotificationType type, String title, String message, boolean read,
                                  Instant createdAt) {
    }

    public record UnreadCount(long unread) {
    }
}
