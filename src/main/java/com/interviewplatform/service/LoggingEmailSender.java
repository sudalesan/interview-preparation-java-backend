package com.interviewplatform.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.interviewplatform.config.AppProperties;

/**
 * Development email sender: no SMTP server is configured, so the reset link is written to the server log when
 * app.mail.log-reset-links is true (never in production). In production the link is NOT logged.
 */
@Component
public class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    private final boolean logLinks;

    public LoggingEmailSender(AppProperties props) {
        this.logLinks = props.mail().logResetLinks();
    }

    @Override
    public void sendPasswordReset(String toEmail, String resetLink) {
        if (logLinks) {
            log.info("[DEV EMAIL] Password reset link for {}: {}", toEmail, resetLink);
        } else {
            log.warn("Password reset requested but no email provider is configured; nothing was sent.");
        }
    }
}
