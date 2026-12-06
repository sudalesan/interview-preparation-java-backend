package com.interviewplatform.service;

/** Outbound email abstraction. Replace the logging implementation with SMTP/SES/etc. for production. */
public interface EmailSender {

    void sendPasswordReset(String toEmail, String resetLink);
}
