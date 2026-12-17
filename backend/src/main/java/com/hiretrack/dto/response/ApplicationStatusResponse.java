package com.hiretrack.dto.response;

import java.time.LocalDateTime;
import com.hiretrack.entity.ApplicationStatus;

public record ApplicationStatusResponse(Long id, ApplicationStatus applicationStatus, LocalDateTime updatedAt) {
}
