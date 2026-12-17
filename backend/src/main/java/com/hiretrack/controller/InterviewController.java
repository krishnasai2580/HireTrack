package com.hiretrack.controller;

import java.util.List;
import java.util.Locale;
import com.hiretrack.dto.request.InterviewRequest;
import com.hiretrack.dto.request.InterviewStatusRequest;
import com.hiretrack.dto.response.InterviewResponse;
import com.hiretrack.entity.UserRole;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.InterviewService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/interviews")
public class InterviewController {
    private final InterviewService interviews;

    public InterviewController(InterviewService interviews) {
        this.interviews = interviews;
    }

    @PostMapping
    @PreAuthorize("hasRole('RECRUITER')")
    public ResponseEntity<InterviewResponse> create(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody InterviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                interviews.createForRecruiter(JwtUserId.fromVerifiedToken(jwt), request));
    }

    @GetMapping("/application/{applicationId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'RECRUITER')")
    public List<InterviewResponse> byOwnedApplication(@AuthenticationPrincipal Jwt jwt,
            @PathVariable Long applicationId) {
        UserRole role = UserRole.valueOf(jwt.getClaimAsString("role").toUpperCase(Locale.ROOT));
        return interviews.findForUser(JwtUserId.fromVerifiedToken(jwt), role, applicationId);
    }

    @PatchMapping("/{interviewId}/status")
    @PreAuthorize("hasRole('RECRUITER')")
    public InterviewResponse changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable Long interviewId,
            @Valid @RequestBody InterviewStatusRequest request) {
        return interviews.changeStatusForRecruiter(JwtUserId.fromVerifiedToken(jwt), interviewId, request);
    }
}