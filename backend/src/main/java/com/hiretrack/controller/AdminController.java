package com.hiretrack.controller;

import com.hiretrack.dto.request.CompanyVerificationRequest;
import com.hiretrack.dto.request.RecruiterProfileRequest;
import com.hiretrack.dto.response.AdminApplicationResponse;
import com.hiretrack.dto.response.AdminDashboardResponse;
import com.hiretrack.dto.response.AdminPagedResponse;
import com.hiretrack.dto.response.AdminCompanyResponse;
import com.hiretrack.dto.response.CompanyVerificationDocumentResponse;
import com.hiretrack.dto.request.CompanyLegalDetailsRequest;
import com.hiretrack.entity.CompanyDocumentType;
import com.hiretrack.service.CompanyVerificationService;
import com.hiretrack.security.JwtUserId;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.multipart.MultipartFile;
import com.hiretrack.dto.response.JobResponse;
import com.hiretrack.dto.response.RecruiterProfileResponse;
import com.hiretrack.dto.response.UserResponse;
import com.hiretrack.service.AdminManagementService;
import com.hiretrack.service.CompanyService;
import com.hiretrack.service.RecruiterProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final CompanyService companies;
    private final RecruiterProfileService recruiters;
    private final AdminManagementService management;
    private final CompanyVerificationService verification;

    public AdminController(CompanyService companies, RecruiterProfileService recruiters,
            AdminManagementService management, CompanyVerificationService verification) {
        this.companies = companies;
        this.recruiters = recruiters;
        this.management = management;
        this.verification = verification;
    }

    @PatchMapping("/companies/{companyId}/verification")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminCompanyResponse updateCompanyVerification(@AuthenticationPrincipal Jwt jwt, @PathVariable Long companyId,
            @Valid @RequestBody CompanyVerificationRequest request) {
        return verification.review(companyId, JwtUserId.fromVerifiedToken(jwt), request);
    }

    @PutMapping("/companies/{companyId}/legal-details")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminCompanyResponse updateCompanyLegalDetails(@PathVariable Long companyId,
            @Valid @RequestBody CompanyLegalDetailsRequest request) {
        return verification.updateLegalDetails(companyId, request);
    }

    @GetMapping("/companies/{companyId}/documents")
    @PreAuthorize("hasRole('ADMIN')")
    public java.util.List<CompanyVerificationDocumentResponse> companyDocuments(@PathVariable Long companyId) {
        return verification.documents(companyId);
    }

    @PostMapping(value = "/companies/{companyId}/documents", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CompanyVerificationDocumentResponse> uploadCompanyDocument(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long companyId,
            @RequestParam CompanyDocumentType documentType, @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(verification.upload(companyId,
                JwtUserId.fromVerifiedToken(jwt), documentType, file));
    }

    @PostMapping("/recruiters")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RecruiterProfileResponse> onboardRecruiter(
            @Valid @RequestBody RecruiterProfileRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(recruiters.onboardByAdmin(request));
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminDashboardResponse dashboard() {
        return management.dashboard();
    }

    @GetMapping("/students")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminPagedResponse<UserResponse> students(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return management.students(pageable);
    }

    @GetMapping("/recruiters")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminPagedResponse<RecruiterProfileResponse> recruiters(
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return management.recruiters(pageable);
    }

    @GetMapping("/companies")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminPagedResponse<AdminCompanyResponse> allCompanies(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return management.companies(pageable);
    }

    @GetMapping("/jobs")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminPagedResponse<JobResponse> allJobs(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return management.jobs(pageable);
    }

    @GetMapping("/applications")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminPagedResponse<AdminApplicationResponse> allApplications(
            @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return management.applications(pageable);
    }
}
