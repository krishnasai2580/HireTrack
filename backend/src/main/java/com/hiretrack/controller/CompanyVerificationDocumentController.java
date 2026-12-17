package com.hiretrack.controller;

import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.CompanyVerificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/companies/{companyId}/verification-documents")
public class CompanyVerificationDocumentController {
    private final CompanyVerificationService verification;

    public CompanyVerificationDocumentController(CompanyVerificationService verification) {
        this.verification = verification;
    }

    @GetMapping("/{documentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt, @PathVariable Long companyId,
            @PathVariable Long documentId) {
        var file = verification.download(companyId, documentId, JwtUserId.fromVerifiedToken(jwt),
                jwt.getClaimAsString("role"));
        return verification.asDownload(file);
    }
}
