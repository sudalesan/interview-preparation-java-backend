package com.interviewplatform.dto;

import java.time.Instant;

public record ResumeDto(String originalFilename, long fileSize, String contentType, Instant uploadedAt) {
}
