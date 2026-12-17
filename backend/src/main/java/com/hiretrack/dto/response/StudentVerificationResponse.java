package com.hiretrack.dto.response;

import com.hiretrack.entity.ProfileCategory;
import com.hiretrack.entity.StudentVerificationStatus;
import java.time.LocalDateTime;
import java.util.List;

public record StudentVerificationResponse(Long requestId, Long studentProfileId, String studentName,
        String studentEmail, ProfileCategory profileCategory, String institutionName,
        String verifiedPersonalEmail, String registrationNumber, String department, Integer graduationYear,
        StudentVerificationStatus status, LocalDateTime emailVerifiedAt, LocalDateTime submittedAt,
        Long reviewerId, LocalDateTime reviewedAt, String reviewReason,
        List<StudentVerificationDocumentResponse> documents) { }
