package com.hiretrack.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdminPasswordResetDecisionRequest(
        @NotNull AdminPasswordResetDecision decision,
        @Size(max = 1000) String reason) {
}
