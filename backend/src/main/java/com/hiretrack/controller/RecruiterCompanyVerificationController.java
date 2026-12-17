package com.hiretrack.controller;

import com.hiretrack.dto.request.CompanyLegalDetailsRequest;
import com.hiretrack.dto.response.AdminCompanyResponse;
import com.hiretrack.dto.response.CompanyVerificationDocumentResponse;
import com.hiretrack.entity.CompanyDocumentType;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.CompanyVerificationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/recruiters/me/company/verification")
@PreAuthorize("hasRole('RECRUITER')")
public class RecruiterCompanyVerificationController {
    private final CompanyVerificationService verification;

    public RecruiterCompanyVerificationController(CompanyVerificationService verification) {
        this.verification = verification;
    }

    @GetMapping
    public AdminCompanyResponse submission(@AuthenticationPrincipal Jwt jwt) {
        return verification.myCompanySubmission(JwtUserId.fromVerifiedToken(jwt));
    }

    @PutMapping("/legal-details")
    public AdminCompanyResponse updateLegalDetails(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CompanyLegalDetailsRequest request) {
        return verification.updateMyCompanyLegalDetails(JwtUserId.fromVerifiedToken(jwt), request);
    }

    @GetMapping("/documents")
    public List<CompanyVerificationDocumentResponse> documents(@AuthenticationPrincipal Jwt jwt) {
        return verification.myCompanyDocuments(JwtUserId.fromVerifiedToken(jwt));
    }

    @PostMapping(value = "/documents", consumes = "multipart/form-data")
    public ResponseEntity<CompanyVerificationDocumentResponse> uploadDocument(@AuthenticationPrincipal Jwt jwt,
            @RequestParam CompanyDocumentType documentType, @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(verification.uploadMyCompanyDocument(
                JwtUserId.fromVerifiedToken(jwt), documentType, file));
    }
}
