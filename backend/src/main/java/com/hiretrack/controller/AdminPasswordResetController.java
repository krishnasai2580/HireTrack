package com.hiretrack.controller;

import com.hiretrack.dto.request.AdminPasswordResetDecisionRequest;
import com.hiretrack.dto.request.AdminTemporaryPasswordRequest;
import com.hiretrack.dto.response.AdminPagedResponse;
import com.hiretrack.dto.response.AdminPasswordResetRequestResponse;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.AdminPasswordResetService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import com.hiretrack.dto.response.TemporaryPasswordResponse;

@RestController
@RequestMapping("/api/admin/password-reset-requests")
@PreAuthorize("hasRole('ADMIN')")
public class AdminPasswordResetController {
    private final AdminPasswordResetService requests;

    public AdminPasswordResetController(AdminPasswordResetService requests) {
        this.requests = requests;
    }

    @GetMapping("/pending")
    public AdminPagedResponse<AdminPasswordResetRequestResponse> pending(
            @PageableDefault(size = 20) Pageable pageable) {
        return requests.pending(pageable);
    }

    @GetMapping("/history")
    public AdminPagedResponse<AdminPasswordResetRequestResponse> history(
            @PageableDefault(size = 20) Pageable pageable) {
        return requests.history(pageable);
    }

    @GetMapping("/{requestId}")
    public AdminPasswordResetRequestResponse detail(@PathVariable Long requestId) {
        return requests.detail(requestId);
    }

    @PatchMapping("/{requestId}/decision")
    public AdminPasswordResetRequestResponse decide(@AuthenticationPrincipal Jwt jwt,
            @PathVariable Long requestId, @Valid @RequestBody AdminPasswordResetDecisionRequest decision) {
        return requests.decide(requestId, JwtUserId.fromVerifiedToken(jwt), decision);
    }

    @PostMapping("/temporary-password/generate")
    public ResponseEntity<TemporaryPasswordResponse> generateTemporaryPassword() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(requests.generateTemporaryPassword());
    }

    @PostMapping("/{requestId}/temporary-password")
    public AdminPasswordResetRequestResponse sendTemporaryPassword(@AuthenticationPrincipal Jwt jwt,
            @PathVariable Long requestId, @Valid @RequestBody AdminTemporaryPasswordRequest request) {
        return requests.sendTemporaryPassword(requestId, JwtUserId.fromVerifiedToken(jwt), request.temporaryPassword());
    }
}
