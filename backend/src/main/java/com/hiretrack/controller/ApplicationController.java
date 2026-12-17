package com.hiretrack.controller;

import java.util.List;
import com.hiretrack.dto.request.ApplicationRequest;
import com.hiretrack.dto.request.ApplicationStatusRequest;
import com.hiretrack.dto.response.ApplicationResponse;
import com.hiretrack.dto.response.ApplicationStatusResponse;
import com.hiretrack.dto.response.RecruiterApplicationResponse;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.ApplicationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {
    private final ApplicationService applications;

    public ApplicationController(ApplicationService applications) {
        this.applications = applications;
    }

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApplicationResponse> apply(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ApplicationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(applications.applyForStudent(JwtUserId.fromVerifiedToken(jwt), request));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public List<ApplicationResponse> myApplications(@AuthenticationPrincipal Jwt jwt) {
        return applications.findForStudent(JwtUserId.fromVerifiedToken(jwt));
    }

    @GetMapping("/job/{jobId}")
    @PreAuthorize("hasRole('RECRUITER')")
    public List<RecruiterApplicationResponse> byOwnedJob(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId) {
        return applications.findForRecruiter(JwtUserId.fromVerifiedToken(jwt), jobId);
    }

    @PatchMapping("/{applicationId}/status")
    @PreAuthorize("hasRole('RECRUITER')")
    public ApplicationStatusResponse updateStatus(@AuthenticationPrincipal Jwt jwt,
            @PathVariable Long applicationId, @Valid @RequestBody ApplicationStatusRequest request) {
        return applications.changeStatusForRecruiter(JwtUserId.fromVerifiedToken(jwt), applicationId, request);
    }
}
