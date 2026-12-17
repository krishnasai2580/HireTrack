package com.hiretrack.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RecruiterProfileRequest(@NotNull @Positive Long userId, @NotNull @Positive Long companyId, @Size(max = 120) String designation) {
}