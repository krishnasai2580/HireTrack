package com.hiretrack.dto.request;

import com.hiretrack.entity.StudentVerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StudentVerificationDecisionRequest(@NotNull StudentVerificationStatus status,
        @Size(max = 2000) String reason) { }
