package com.hiretrack.dto.request;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record StudentProfileRequest(
        @Size(max = 64) String registrationNumber,
        @Size(max = 120) String department,
        @Positive Integer graduationYear,
        @DecimalMin("0.00") @Digits(integer = 3, fraction = 2) BigDecimal cgpa,
        @Size(max = 2048) String resumeUrl,
        String bio) {
}