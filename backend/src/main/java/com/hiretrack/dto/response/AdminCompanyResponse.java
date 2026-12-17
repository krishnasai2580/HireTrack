package com.hiretrack.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import com.hiretrack.entity.CompanyLegalForm;
import com.hiretrack.entity.VerificationStatus;

/** Admin-only legal detail view; these identifiers are not included in public company responses. */
public record AdminCompanyResponse(Long id, String companyName, String legalName, CompanyLegalForm legalForm,
        String cinLlpin, String gstin, String officialBusinessEmail, String registeredAddress,
        LocalDate incorporationDate, String description, String website, String industry, String location,
        VerificationStatus verificationStatus, Long reviewerId, LocalDateTime reviewedAt, String reviewReason,
        LocalDateTime createdAt) { }
