package com.hiretrack.service;

import java.util.List;
import com.hiretrack.dto.request.CompanyRequest;
import com.hiretrack.dto.response.CompanyResponse;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.CompanyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {
    private final CompanyRepository companies;
    public CompanyService(CompanyRepository companies) { this.companies = companies; }

    @Transactional
    public CompanyResponse create(CompanyRequest request) {
        Company company = new Company(request.companyName().trim());
        company.updateDetails(request.description(), request.website(), request.industry(), request.location());
        applyLegalDetails(company, request.legalName(), request.legalForm(), request.cinLlpin(), request.gstin(),
                request.officialBusinessEmail(), request.registeredAddress(), request.incorporationDate());
        return toResponse(companies.save(company));
    }

    @Transactional(readOnly = true)
    public CompanyResponse getById(Long id) {
        return companies.findById(id).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found: " + id));
    }

    @Transactional(readOnly = true)
    public CompanyResponse getVerifiedById(Long id) {
        Company company = companies.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found: " + id));
        if (company.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new ResourceNotFoundException("Company not found: " + id);
        }
        return toResponse(company);
    }

    @Transactional(readOnly = true)
    public List<CompanyResponse> findByVerificationStatus(VerificationStatus status) {
        return companies.findAllByVerificationStatus(status).stream().map(this::toResponse).toList();
    }

    @Transactional
    public CompanyResponse updateVerificationStatus(Long companyId, VerificationStatus requestedStatus) {
        Company company = companies.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found: " + companyId));
        if (requestedStatus != VerificationStatus.VERIFIED && requestedStatus != VerificationStatus.REJECTED) {
            throw new InvalidOperationException("Company verification status must be VERIFIED or REJECTED.");
        }
        if (company.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ConflictException("Company verification has already been decided.");
        }
        company.changeVerificationStatus(requestedStatus);
        return toResponse(companies.save(company));
    }

    private CompanyResponse toResponse(Company c) {
        return new CompanyResponse(c.getId(), c.getCompanyName(), c.getDescription(), c.getWebsite(),
                c.getIndustry(), c.getLocation(), c.getVerificationStatus(), c.getCreatedAt());
    }

    private void applyLegalDetails(Company company, String legalName, com.hiretrack.entity.CompanyLegalForm legalForm,
            String cinLlpin, String gstin, String officialEmail, String address, java.time.LocalDate incorporationDate) {
        if (legalForm == com.hiretrack.entity.CompanyLegalForm.LIMITED_LIABILITY_PARTNERSHIP) {
            if (cinLlpin == null || !cinLlpin.trim().matches("(?i)[A-Z0-9]{7}")) {
                throw new InvalidOperationException("An LLP must provide a valid seven-character LLPIN.");
            }
        } else if (legalForm == com.hiretrack.entity.CompanyLegalForm.PRIVATE_LIMITED
                || legalForm == com.hiretrack.entity.CompanyLegalForm.PUBLIC_LIMITED) {
            if (cinLlpin == null || !cinLlpin.trim().matches("(?i)[A-Z0-9]{21}")) {
                throw new InvalidOperationException("A limited company must provide a valid 21-character CIN.");
            }
        }
        if (incorporationDate != null && incorporationDate.isAfter(java.time.LocalDate.now())) {
            throw new InvalidOperationException("Incorporation date cannot be in the future.");
        }
        company.updateLegalDetails(legalName.trim(), legalForm,
                cinLlpin == null || cinLlpin.isBlank() ? null : cinLlpin.trim().toUpperCase(java.util.Locale.ROOT),
                gstin == null || gstin.isBlank() ? null : gstin.trim().toUpperCase(java.util.Locale.ROOT),
                officialEmail.trim(), address.trim(), incorporationDate);
    }
}
