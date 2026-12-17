package com.hiretrack.controller;

import java.util.List;
import com.hiretrack.dto.request.CompanyRequest;
import com.hiretrack.dto.response.CompanyResponse;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.service.CompanyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/companies")
public class CompanyController {
    private final CompanyService companies;

    public CompanyController(CompanyService companies) {
        this.companies = companies;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CompanyResponse> create(@Valid @RequestBody CompanyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(companies.create(request));
    }

    @GetMapping("/{companyId}")
    public CompanyResponse getVerifiedById(@PathVariable Long companyId) {
        return companies.getVerifiedById(companyId);
    }

    @GetMapping("/verified")
    public List<CompanyResponse> verifiedCompanies() {
        return companies.findByVerificationStatus(VerificationStatus.VERIFIED);
    }
}