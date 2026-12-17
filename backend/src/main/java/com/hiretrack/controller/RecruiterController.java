package com.hiretrack.controller;

import com.hiretrack.dto.response.AdminPagedResponse;
import com.hiretrack.dto.response.JobResponse;
import com.hiretrack.dto.response.RecruiterDashboardResponse;
import com.hiretrack.dto.response.RecruiterWorkspaceProfileResponse;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.RecruiterWorkspaceService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recruiters/me")
public class RecruiterController {
    private final RecruiterWorkspaceService workspace;

    public RecruiterController(RecruiterWorkspaceService workspace) {
        this.workspace = workspace;
    }

    @GetMapping("/profile")
    @PreAuthorize("hasRole('RECRUITER')")
    public RecruiterWorkspaceProfileResponse profile(@AuthenticationPrincipal Jwt jwt) {
        return workspace.profile(JwtUserId.fromVerifiedToken(jwt));
    }

    @GetMapping("/jobs")
    @PreAuthorize("hasRole('RECRUITER')")
    public AdminPagedResponse<JobResponse> jobs(@AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return workspace.jobs(JwtUserId.fromVerifiedToken(jwt), pageable);
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('RECRUITER')")
    public RecruiterDashboardResponse dashboard(@AuthenticationPrincipal Jwt jwt) {
        return workspace.dashboard(JwtUserId.fromVerifiedToken(jwt));
    }
}
