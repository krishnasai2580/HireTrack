package com.hiretrack.dto.request;

import com.hiretrack.entity.VerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CompanyVerificationRequest(@NotNull VerificationStatus status, @Size(max = 2000) String reason) {
}
