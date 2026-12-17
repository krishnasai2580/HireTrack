package com.hiretrack.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.hiretrack.entity.ApplicationStatus;

public record RecruiterApplicationResponse(
        Long id,
        Long studentProfileId,
        Long jobId,
        String jobTitle,
        String studentFullName,
        String studentEmail,
        String department,
        Integer graduationYear,
        BigDecimal cgpa,
        String resumeUrl,
        boolean resumeAvailable,
        String resumeFilename,
        ApplicationStatus applicationStatus,
        LocalDateTime appliedAt) {
}
