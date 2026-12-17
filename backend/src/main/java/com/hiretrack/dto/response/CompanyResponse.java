package com.hiretrack.dto.response;

import java.time.LocalDateTime;
import com.hiretrack.entity.VerificationStatus;

public record CompanyResponse(Long id, String companyName, String description, String website,
        String industry, String location, VerificationStatus verificationStatus, LocalDateTime createdAt) {
}