package com.interviewplatform.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import com.interviewplatform.exception.BadRequestException;

/** Validates an uploaded resume. The file content is checked, not just the name or the client supplied type. */
public final class ResumeFileValidator {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private ResumeFileValidator() {
    }

    public static void validate(String originalName, String contentType, byte[] content) {
        if (content == null || content.length == 0) {
            throw new BadRequestException("Choose a PDF file to upload.");
        }
        if (content.length > MAX_BYTES) {
            throw new BadRequestException("The file is too large. The maximum size is 5 MB.");
        }
        if (originalName == null || !originalName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new BadRequestException("Only PDF files are allowed.");
        }
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("application/pdf")) {
            throw new BadRequestException("Only PDF files are allowed.");
        }
        if (content.length < PDF_MAGIC.length) {
            throw new BadRequestException("The file is not a valid PDF.");
        }
        for (int i = 0; i < PDF_MAGIC.length; i++) {
            if (content[i] != PDF_MAGIC[i]) {
                throw new BadRequestException("The file is not a valid PDF.");
            }
        }
    }

    /** A display-only name: no path separators or control characters, limited length. */
    public static String safeDisplayName(String originalName) {
        String name = originalName == null ? "resume.pdf" : originalName;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\p{Cntrl}<>:\"|?*]", "_").trim();
        if (name.isEmpty()) {
            name = "resume.pdf";
        }
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }
}
