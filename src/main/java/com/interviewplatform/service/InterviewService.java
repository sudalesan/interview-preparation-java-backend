package com.interviewplatform.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.dto.InterviewDtos.InterviewRequest;
import com.interviewplatform.dto.InterviewDtos.InterviewResponse;
import com.interviewplatform.dto.PageResponse;
import com.interviewplatform.entity.Interview;
import com.interviewplatform.entity.InterviewStatus;
import com.interviewplatform.entity.InterviewType;
import com.interviewplatform.exception.ResourceNotFoundException;
import com.interviewplatform.mapper.Mappers;
import com.interviewplatform.repository.InterviewRepository;

@Service
public class InterviewService {

    private static final Set<String> SORT_FIELDS = Set.of("interviewAt", "companyName", "createdAt", "status");

    private final InterviewRepository interviews;
    private final Clock clock;

    public InterviewService(InterviewRepository interviews, Clock clock) {
        this.interviews = interviews;
        this.clock = clock;
    }

    @Transactional
    public InterviewResponse create(Long userId, InterviewRequest r) {
        Interview i = new Interview();
        i.setUserId(userId);
        apply(i, r);
        return toResponse(interviews.save(i));
    }

    @Transactional(readOnly = true)
    public InterviewResponse get(Long userId, Long id) {
        return toResponse(find(userId, id));
    }

    @Transactional
    public InterviewResponse update(Long userId, Long id, InterviewRequest r) {
        Interview i = find(userId, id);
        apply(i, r);
        return toResponse(interviews.save(i));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        interviews.delete(find(userId, id));
    }

    @Transactional(readOnly = true)
    public PageResponse<InterviewResponse> search(Long userId, String q, InterviewStatus status, InterviewType type,
                                                  int page, int size, String sortBy, String direction) {
        Specification<Interview> spec = Specs.owner(userId);
        if (q != null && !q.isBlank()) {
            spec = spec.and(Specs.containsAny(q, "companyName", "jobRole"));
        }
        if (status != null) {
            spec = spec.and(Specs.equal("status", status));
        }
        if (type != null) {
            spec = spec.and(Specs.equal("type", type));
        }
        String field = sortBy != null && SORT_FIELDS.contains(sortBy) ? sortBy : "interviewAt";
        Sort.Direction dir = "desc".equalsIgnoreCase(direction) ? Sort.Direction.DESC : Sort.Direction.ASC;
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50),
                Sort.by(dir, field).and(Sort.by(Sort.Direction.ASC, "id")));
        Page<Interview> result = interviews.findAll(spec, pageable);
        LocalDate today = LocalDate.now(clock);
        return PageResponse.of(result, i -> Mappers.toInterviewResponse(i, today));
    }

    /** Ownership check: another user's id returns 404, so existence is not revealed. */
    private Interview find(Long userId, Long id) {
        return interviews.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found."));
    }

    private void apply(Interview i, InterviewRequest r) {
        i.setCompanyName(r.companyName().trim());
        i.setJobRole(r.jobRole().trim());
        i.setInterviewAt(r.interviewAt());
        i.setType(r.type());
        i.setLocation(blankToNull(r.location()));
        i.setMeetingLink(blankToNull(r.meetingLink()));
        i.setNotes(blankToNull(r.notes()));
        i.setStatus(r.status() == null ? (i.getStatus() == null ? InterviewStatus.SCHEDULED : i.getStatus()) : r.status());
    }

    private InterviewResponse toResponse(Interview i) {
        return Mappers.toInterviewResponse(i, LocalDate.now(clock));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
