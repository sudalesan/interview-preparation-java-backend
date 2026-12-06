package com.interviewplatform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.interviewplatform.exception.BadRequestException;

class ResumeFileValidatorTest {

    private static final byte[] PDF = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    @Test
    void acceptsARealLookingPdf() {
        assertThatCode(() -> ResumeFileValidator.validate("My CV.pdf", "application/pdf", PDF)).doesNotThrowAnyException();
    }

    @Test
    void rejectsWrongExtension() {
        assertThatThrownBy(() -> ResumeFileValidator.validate("cv.docx", "application/pdf", PDF))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ResumeFileValidator.validate("cv.pdf.exe", "application/pdf", PDF))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsWrongContentType() {
        assertThatThrownBy(() -> ResumeFileValidator.validate("cv.pdf", "text/html", PDF))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsFilesThatAreNotPdfsEvenWithAPdfName() {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> ResumeFileValidator.validate("cv.pdf", "application/pdf", html))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("not a valid PDF");
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertThatThrownBy(() -> ResumeFileValidator.validate("cv.pdf", "application/pdf", new byte[0]))
                .isInstanceOf(BadRequestException.class);
        byte[] big = new byte[(int) ResumeFileValidator.MAX_BYTES + 1];
        System.arraycopy(PDF, 0, big, 0, PDF.length);
        assertThatThrownBy(() -> ResumeFileValidator.validate("cv.pdf", "application/pdf", big))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("too large");
    }

    @Test
    void displayNameNeverContainsPathsOrControlCharacters() {
        assertThat(ResumeFileValidator.safeDisplayName("../../etc/passwd.pdf")).isEqualTo("passwd.pdf");
        assertThat(ResumeFileValidator.safeDisplayName("C:\\Users\\me\\cv.pdf")).isEqualTo("cv.pdf");
        assertThat(ResumeFileValidator.safeDisplayName("a<script>.pdf")).doesNotContain("<").doesNotContain(">");
        assertThat(ResumeFileValidator.safeDisplayName(null)).isEqualTo("resume.pdf");
    }
}
