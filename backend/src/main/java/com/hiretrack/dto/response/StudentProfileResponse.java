package com.hiretrack.dto.response;

import java.math.BigDecimal;

public record StudentProfileResponse(Long id, Long userId, String registrationNumber, String department,
        Integer graduationYear, BigDecimal cgpa, String resumeUrl, String bio) {
}