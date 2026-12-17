package com.hiretrack.controller;

import com.hiretrack.dto.request.StudentVerificationDecisionRequest;
import com.hiretrack.dto.response.AdminPagedResponse;
import com.hiretrack.dto.response.StudentVerificationResponse;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.StudentEducationalVerificationService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/student-verifications")
@PreAuthorize("hasRole('ADMIN')")
public class AdminStudentVerificationController {
    private final StudentEducationalVerificationService verification;

    public AdminStudentVerificationController(StudentEducationalVerificationService verification) {
        this.verification = verification;
    }

    @GetMapping
    public AdminPagedResponse<StudentVerificationResponse> pending(
            @PageableDefault(size = 20, sort = "submittedAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return verification.pending(pageable);
    }

    @GetMapping("/{requestId}")
    public StudentVerificationResponse detail(@PathVariable Long requestId) {
        return verification.adminDetail(requestId);
    }

    @GetMapping("/{requestId}/documents/{documentId}")
    public ResponseEntity<byte[]> download(@PathVariable Long requestId, @PathVariable Long documentId) {
        return verification.asDownload(verification.downloadForAdmin(requestId, documentId));
    }

    @PatchMapping("/{requestId}/decision")
    public StudentVerificationResponse review(@AuthenticationPrincipal Jwt jwt, @PathVariable Long requestId,
            @Valid @RequestBody StudentVerificationDecisionRequest decision) {
        return verification.review(requestId, JwtUserId.fromVerifiedToken(jwt), decision);
    }
}
