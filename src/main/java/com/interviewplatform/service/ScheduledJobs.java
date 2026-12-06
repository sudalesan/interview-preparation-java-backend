package com.interviewplatform.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.interviewplatform.entity.User;
import com.interviewplatform.repository.UserRepository;

/** Hourly reminder generation for all enabled users and daily cleanup of expired refresh tokens. */
@Component
public class ScheduledJobs {

    private static final Logger log = LoggerFactory.getLogger(ScheduledJobs.class);

    private final UserRepository users;
    private final NotificationService notifications;
    private final RefreshTokenService refreshTokens;

    public ScheduledJobs(UserRepository users, NotificationService notifications, RefreshTokenService refreshTokens) {
        this.users = users;
        this.notifications = notifications;
        this.refreshTokens = refreshTokens;
    }

    @Scheduled(cron = "0 5 * * * *")
    public void generateReminders() {
        int page = 0;
        Page<User> batch;
        do {
            batch = users.findAll(PageRequest.of(page++, 200));
            for (User u : batch.getContent()) {
                if (!u.isEnabled()) {
                    continue;
                }
                try {
                    notifications.generateFor(u.getId());
                } catch (RuntimeException ex) {
                    log.warn("Reminder generation failed for user {}", u.getId(), ex);
                }
            }
        } while (batch.hasNext());
    }

    @Scheduled(cron = "0 30 3 * * *")
    public void cleanupExpiredTokens() {
        int removed = refreshTokens.deleteExpired();
        log.info("Removed {} expired refresh token(s)", removed);
    }
}
