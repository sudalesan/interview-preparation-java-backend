package com.interviewplatform.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.interviewplatform.dto.ResumeDto;
import com.interviewplatform.entity.Resume;
import com.interviewplatform.exception.BadRequestException;
import com.interviewplatform.exception.ResourceNotFoundException;
import com.interviewplatform.mapper.Mappers;
import com.interviewplatform.repository.ResumeRepository;

/** One PDF resume per user. Every operation is scoped by the authenticated user id (no client supplied ids). */
@Service
public class ResumeService {

    private static final Logger log = LoggerFactory.getLogger(ResumeService.class);

    public record ResumeFile(Path path, String filename, long size) {
    }

    private final ResumeRepository resumes;
    private final FileStorageService storage;

    public ResumeService(ResumeRepository resumes, FileStorageService storage) {
        this.resumes = resumes;
        this.storage = storage;
    }

    @Transactional
    public ResumeDto upload(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Choose a PDF file to upload.");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ResumeFileValidator.validate(file.getOriginalFilename(), file.getContentType(), content);

        String newStoredName = UUID.randomUUID().toString();
        Resume resume = resumes.findByUserId(userId).orElseGet(() -> {
            Resume r = new Resume();
            r.setUserId(userId);
            return r;
        });
        String oldStoredName = resume.getStoredFilename();

        storage.store(userId, newStoredName, content);
        try {
            resume.setOriginalFilename(ResumeFileValidator.safeDisplayName(file.getOriginalFilename()));
            resume.setStoredFilename(newStoredName);
            resume.setContentType("application/pdf");
            resume.setFileSize((long) content.length);
            resume.setSha256(TokenHasher.sha256Hex(new String(content, java.nio.charset.StandardCharsets.ISO_8859_1)));
            resume = resumes.saveAndFlush(resume);
        } catch (RuntimeException ex) {
            storage.delete(userId, newStoredName);
            throw ex;
        }
        if (oldStoredName != null) {
            storage.delete(userId, oldStoredName);
        }
        return Mappers.toResumeDto(resume);
    }

    @Transactional(readOnly = true)
    public ResumeDto metadata(Long userId) {
        return Mappers.toResumeDto(find(userId));
    }

    @Transactional(readOnly = true)
    public ResumeFile open(Long userId) {
        Resume r = find(userId);
        Path path = storage.path(userId, r.getStoredFilename());
        if (!Files.isReadable(path)) {
            log.error("Stored resume file is missing for user {}", userId);
            throw new ResourceNotFoundException("Resume file not found.");
        }
        return new ResumeFile(path, r.getOriginalFilename(), r.getFileSize());
    }

    @Transactional
    public void delete(Long userId) {
        Resume r = find(userId);
        resumes.delete(r);
        resumes.flush();
        storage.delete(userId, r.getStoredFilename());
    }

    /** Used when an account is deleted: the database rows go away by cascade, the files are removed here. */
    public void deleteStoredFileFor(Long userId) {
        storage.deleteUserDirectory(userId);
    }

    private Resume find(Long userId) {
        return resumes.findByUserId(userId).orElseThrow(() -> new ResourceNotFoundException("No resume uploaded yet."));
    }
}
