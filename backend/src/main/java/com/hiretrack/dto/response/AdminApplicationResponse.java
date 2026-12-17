package com.hiretrack.dto.response;

import java.time.LocalDateTime;
import com.hiretrack.entity.ApplicationStatus;

/** Admin listing projection intentionally omits the candidate's private resume URL. */
public record AdminApplicationResponse(Long id, Long studentProfileId, Long jobId,
        ApplicationStatus applicationStatus, LocalDateTime appliedAt) {
}
