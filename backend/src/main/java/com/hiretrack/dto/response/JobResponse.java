package com.hiretrack.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.hiretrack.entity.EmploymentType;
import com.hiretrack.entity.JobStatus;

public record JobResponse(Long id, Long companyId, String title, String description, String location,
        EmploymentType employmentType, BigDecimal minimumCgpa, Integer graduationYear,
        LocalDateTime applicationDeadline, JobStatus jobStatus, LocalDateTime createdAt) {
}
