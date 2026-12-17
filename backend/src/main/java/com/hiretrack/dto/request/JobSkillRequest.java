package com.hiretrack.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record JobSkillRequest(@NotNull @Positive Long jobId, @NotBlank @Size(max = 100) String skillName) {
}