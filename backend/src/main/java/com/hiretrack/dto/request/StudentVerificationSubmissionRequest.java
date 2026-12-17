package com.hiretrack.dto.request;

import com.hiretrack.entity.ProfileCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record StudentVerificationSubmissionRequest(
        @NotNull ProfileCategory profileCategory,
        @NotBlank @Size(max = 200) String institutionName,
        @NotBlank @Size(max = 64) String registrationNumber,
        @NotBlank @Size(max = 120) String department,
        @NotNull @Positive Integer graduationYear) { }
