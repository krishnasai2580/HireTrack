package com.hiretrack.controller;

import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.StudentResumeService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/applications")
@PreAuthorize("hasRole('RECRUITER')")
public class RecruiterResumeController {
    private final StudentResumeService resumes;
    public RecruiterResumeController(StudentResumeService resumes) { this.resumes = resumes; }

    @GetMapping("/{applicationId}/resume")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt, @PathVariable Long applicationId) {
        return resumes.asDownload(resumes.resumeForRecruiter(JwtUserId.fromVerifiedToken(jwt), applicationId));
    }
}
