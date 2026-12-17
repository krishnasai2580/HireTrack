package com.hiretrack.dto.response;

import java.time.LocalDateTime;
import com.hiretrack.entity.ApplicationStatus;
import com.hiretrack.entity.JobStatus;

public record ApplicationResponse(Long id, Long studentProfileId, Long jobId, String resumeUrl,
        ApplicationStatus applicationStatus, LocalDateTime appliedAt, String jobTitle,
        String companyName, JobStatus jobStatus) {
}
