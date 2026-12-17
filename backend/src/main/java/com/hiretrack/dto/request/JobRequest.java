package com.hiretrack.dto.request;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.hiretrack.entity.EmploymentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record JobRequest(
        @NotNull @Positive Long companyId,
        @NotBlank @Size(max = 200) String title,
        @NotBlank String description,
        @Size(max = 180) String location,
        @NotNull EmploymentType employmentType,
        @DecimalMin("0.00") @Digits(integer = 3, fraction = 2) BigDecimal minimumCgpa,
        @Positive Integer graduationYear,
        LocalDateTime applicationDeadline) {
}