package com.hiretrack.controller;

import java.util.List;
import com.hiretrack.dto.request.JobRequest;
import com.hiretrack.dto.request.JobStatusRequest;
import com.hiretrack.dto.response.JobResponse;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.JobService;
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
@RequestMapping("/api/jobs")
public class JobController {
    private final JobService jobs;

    public JobController(JobService jobs) {
        this.jobs = jobs;
    }

    @GetMapping
    public List<JobResponse> openJobs() {
        return jobs.findOpenJobs();
    }

    @GetMapping("/{jobId}")
    public JobResponse getOpenById(@PathVariable Long jobId) {
        return jobs.getOpenById(jobId);
    }

    @PostMapping
    @PreAuthorize("hasRole('RECRUITER')")
    public ResponseEntity<JobResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody JobRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(jobs.createForRecruiter(JwtUserId.fromVerifiedToken(jwt), request));
    }

    @PatchMapping("/{jobId}/status")
    @PreAuthorize("hasRole('RECRUITER')")
    public JobResponse changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId,
            @Valid @RequestBody JobStatusRequest request) {
        return jobs.changeStatusForRecruiter(JwtUserId.fromVerifiedToken(jwt), jobId, request);
    }
}