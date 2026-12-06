package com.interviewplatform.controller;

import java.nio.charset.StandardCharsets;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.interviewplatform.dto.ResumeDto;
import com.interviewplatform.security.SecurityUtils;
import com.interviewplatform.service.ResumeService;

/** The resume of the authenticated user only: there is no id in the URL, so another user's file cannot be requested. */
@RestController
@RequestMapping("/api/resumes/me")
public class ResumeController {

    private final ResumeService resumes;

    public ResumeController(ResumeService resumes) {
        this.resumes = resumes;
    }

    @GetMapping
    public ResumeDto metadata() {
        return resumes.metadata(SecurityUtils.currentUserId());
    }

    /** Upload, or replace the existing resume. */
    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResumeDto upload(@RequestParam("file") MultipartFile file) {
        return resumes.upload(SecurityUtils.currentUserId(), file);
    }

    /** inline (preview) by default, attachment when download=true. */
    @GetMapping("/file")
    public ResponseEntity<Resource> file(@RequestParam(defaultValue = "false") boolean download) {
        ResumeService.ResumeFile file = resumes.open(SecurityUtils.currentUserId());
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(file.filename(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(file.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .header("Content-Security-Policy", "sandbox")
                .body(new FileSystemResource(file.path()));
    }

    @DeleteMapping
    public ResponseEntity<Void> delete() {
        resumes.delete(SecurityUtils.currentUserId());
        return ResponseEntity.noContent().build();
    }
}
